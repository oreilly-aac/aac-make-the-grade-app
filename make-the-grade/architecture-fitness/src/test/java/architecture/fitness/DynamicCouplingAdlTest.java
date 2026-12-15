package architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import mtg.testing.testtaker.answers.AnswerController;
import mtg.testing.testtaker.answers.AnswerPublisher;
import mtg.testing.testtaker.questions.NextQuestionController;
import mtg.testing.testtaker.questions.QuestionDelivery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;

/** The dynamic-coupling ADL: the two sagas that cross service boundaries. */
@DisplayName("ADL Dynamic Coupling (the sagas)")
class DynamicCouplingAdlTest {

    /** The asynchronous edges of the two sagas, as the consumer side declares them. */
    static final Map<String, Set<String>> LISTENED_QUEUES = Map.of(
            "Test Publisher", Set.of("scheduled-test"),
            "Auto Grader", Set.of("student-answer"),
            "Answer Recorder", Set.of("graded-answer"));

    private static final Map<String, Object> Q1 = Map.of("status", "question", "test_id", "year5-math-a",
            "question_id", "q1", "choices", List.of("24", "42"));

    @Test
    @DisplayName("ASSERT(Communication between services adheres to the defined communication declarations)")
    void communicationMatchesDeclarations() throws Exception {
        Map<String, Set<String>> listeners = new TreeMap<>();
        Classes.PRODUCTION.stream().flatMap(c -> c.getMethods().stream())
                .filter(m -> m.isAnnotatedWith(RabbitListener.class))
                .forEach(m -> listeners.computeIfAbsent(Adl.owningService(m.getOwner().getName()).orElseThrow().name(),
                        k -> new java.util.TreeSet<>()).addAll(List.of(m.getAnnotationOfType(RabbitListener.class).queues())));
        assertThat(listeners).isEqualTo(new TreeMap<>(LISTENED_QUEUES));
        assertThat(StaticCouplingAdlTest.publishingServices()).isEqualTo(StaticCouplingAdlTest.PUBLISHERS);
        assertThat(StaticCouplingAdlTest.proxiedServices("admin-gateway"))
                .as("Admin Gateway TO Reporting AS synchronous").contains("reporting-service");
    }

    @Test
    @DisplayName("ASSERT(No synchronous communication between quanta)")
    void noSynchronousCallsBetweenQuanta() throws Exception {
        Set<String> httpClients = Classes.PRODUCTION.stream()
                .flatMap(c -> c.getDirectDependenciesFromSelf().stream())
                .map(d -> d.getTargetClass().getName())
                .filter(n -> n.startsWith("org.springframework.web.client.") || n.startsWith("java.net.http.")
                        || n.startsWith("org.springframework.web.reactive.function.client.")
                        || n.startsWith("org.springframework.web.service."))
                .collect(Collectors.toSet());
        assertThat(httpClients).as("no service calls another over HTTP").isEmpty();
        for (var gateway : StaticCouplingAdlTest.GATEWAY_QUANTUM.entrySet()) {
            assertThat(StaticCouplingAdlTest.proxiedServices(gateway.getKey()))
                    .allMatch(target -> Adl.SERVICES.stream()
                            .anyMatch(s -> s.as().equals(target) && s.quantum().equals(gateway.getValue())));
        }
    }

    @Test
    @DisplayName("ASSERT(Test Taker returns the next question only after the answer is on the broker)")
    void nextQuestionOnlyAfterTheConfirm() {
        QuestionDelivery delivery = mock(QuestionDelivery.class);
        AnswerPublisher publisher = mock(AnswerPublisher.class);
        when(delivery.current(anyString(), anyString(), anyInt())).thenReturn(Optional.of(Q1));
        when(delivery.advance(anyString(), anyString(), anyString(), anyInt())).thenReturn(Map.of("status", "finished"));
        AnswerController controller = new AnswerController(delivery, publisher, new SimpleMeterRegistry());

        controller.answer(new AnswerController.Submission("q1", "42"), "s-001", "school-1", "t-1", "sid", 5);
        InOrder order = inOrder(publisher, delivery);
        order.verify(publisher).publishConfirmed(any());
        order.verify(delivery).advance("year5-math-a", "s-001", "sid", 5);

        QuestionDelivery stuck = mock(QuestionDelivery.class);
        when(stuck.current(anyString(), anyString(), anyInt())).thenReturn(Optional.of(Q1));
        AnswerPublisher refusing = mock(AnswerPublisher.class);
        doThrow(new AnswerPublisher.AnswerNotDurableException("no confirm")).when(refusing).publishConfirmed(any());
        AnswerController unconfirmed = new AnswerController(stuck, refusing, new SimpleMeterRegistry());
        assertThatThrownBy(() -> unconfirmed.answer(new AnswerController.Submission("q1", "42"),
                "s-001", "school-1", "t-1", "sid", 5)).isInstanceOf(AnswerPublisher.AnswerNotDurableException.class);
        verify(stuck, never()).advance(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("ASSERT(Testing Quantum is temporally coupled to Administration Quantum: Test Taker serves a test only after Test Publisher fills the Question Answer Cache from the scheduled test)")
    void noQuestionBeforeThePublisherFillsTheCache() {
        QuestionDelivery empty = mock(QuestionDelivery.class);
        when(empty.current(anyString(), anyString(), anyInt())).thenReturn(Optional.empty());
        var response = new NextQuestionController(empty).next("s-001", "sid", 5);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).containsEntry("status", "waiting");
    }
}
