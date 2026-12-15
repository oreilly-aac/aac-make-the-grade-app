package architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import mtg.admin.testadmin.scheduling.ScheduledTestMessage;
import mtg.admin.testadmin.scheduling.ScheduledTestPublisher;
import mtg.testing.answerrecorder.writer.GradedAnswer;
import mtg.testing.answerrecorder.writer.GradedAnswerListener;
import mtg.testing.answerrecorder.writer.GradedAnswerRepository;
import mtg.testing.autograder.capture.GradedAnswerMessage;
import mtg.testing.autograder.capture.GradedAnswerPublisher;
import mtg.testing.autograder.capture.StudentAnswer;
import mtg.testing.autograder.capture.StudentAnswerListener;
import mtg.testing.autograder.grade.AutoGrade;
import mtg.testing.testpublisher.loader.CacheLoader;
import mtg.testing.testpublisher.loader.ScheduledTest;
import mtg.testing.testpublisher.loader.ScheduledTestListener;
import mtg.testing.testtaker.answers.AnswerPublisher;
import mtg.testing.testtaker.answers.StudentAnswerMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** mtg-contracts.adl: DESCRIPTION Contract abstraction of each channel a quantum publishes. */
@DisplayName("ADL Contract Coupling (versioned, published, compatible contracts)")
class ContractCouplingAdlTest {

    private static final List<String> CONTRACTS = List.of("scheduled-test", "student-answer", "graded-answer");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("ASSERT(Every published channel declares a Contract Abstraction capability)")
    void everyChannelDeclaresContractAbstraction() {
        for (String contract : CONTRACTS) {
            JsonNode doc = Repo.yaml("contracts/asyncapi/" + contract + ".yaml");
            assertThat(doc.path("asyncapi").asString()).startsWith("3.0");
            assertThat(doc.path("info").path("x-contract-abstraction").asString()).isEqualTo("versioned-event");
            assertThat(doc.path("channels").has(contract)).as("channel %s", contract).isTrue();
            assertThat(SchemaCompatibility.payloadSchema(doc).path("required").toString()).contains("contract_version");
        }
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker carries the version of its contract) - scheduled-test, Test Administration")
    void scheduledTestCarriesVersion() {
        Message message = publishedScheduledTest();
        assertVersioned(message);
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker carries the version of its contract) - student-answer, Test Taker")
    void studentAnswerCarriesVersion() {
        assertVersioned(publishedStudentAnswer());
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker carries the version of its contract) - graded-answer, Auto Grader")
    void gradedAnswerCarriesVersion() {
        assertVersioned(publishedGradedAnswer());
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker carries the version of its contract) - consumers reject an unknown version")
    void consumersRejectAnUnknownVersion() {
        var publisher = new ScheduledTestListener(mock(CacheLoader.class), new SimpleMeterRegistry());
        assertThatThrownBy(() -> publisher.onScheduledTest(new ScheduledTest(2, "t", 5, "x", List.of()), 2))
                .as("Test Publisher").isInstanceOf(AmqpRejectAndDontRequeueException.class);
        var grader = new StudentAnswerListener(mock(AutoGrade.class), mock(GradedAnswerPublisher.class),
                new SimpleMeterRegistry());
        assertThatThrownBy(() -> grader.onStudentAnswer(new StudentAnswer(2, "s", "t", "sc", "x", "q", "a"), 2))
                .as("Auto Grader").isInstanceOf(AmqpRejectAndDontRequeueException.class);
        var recorder = new GradedAnswerListener(mock(GradedAnswerRepository.class), new SimpleMeterRegistry());
        assertThatThrownBy(() -> recorder.record(new GradedAnswer(2, "s", "t", "sc", "x", "q", "a", true), 2))
                .as("Answer Recorder").isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker validates against its published schema) - scheduled-test")
    void scheduledTestValidates() {
        assertValid("scheduled-test", publishedScheduledTest());
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker validates against its published schema) - student-answer")
    void studentAnswerValidates() {
        assertValid("student-answer", publishedStudentAnswer());
    }

    @Test
    @DisplayName("ASSERT(Every message on the broker validates against its published schema) - graded-answer")
    void gradedAnswerValidates() {
        assertValid("graded-answer", publishedGradedAnswer());
    }

    @ParameterizedTest(name = "ASSERT(No change to a published schema breaks its existing consumers) - {0}")
    @ValueSource(strings = {"scheduled-test", "student-answer", "graded-answer"})
    @DisplayName("ASSERT(No change to a published schema breaks its existing consumers)")
    void publishedSchemasStayBackwardCompatible(String contract) {
        JsonNode released = SchemaCompatibility.payloadSchema(Repo.yaml("contracts/released/" + contract + "-v1.yaml"));
        JsonNode current = SchemaCompatibility.payloadSchema(Repo.yaml("contracts/asyncapi/" + contract + ".yaml"));
        assertThat(SchemaCompatibility.breakingChanges(released, current)).isEmpty();
    }

    @ParameterizedTest(name = "ASSERT(No change to a published schema breaks its existing consumers) - the check reports {0} as breaking")
    @ValueSource(strings = {"removed-required-field", "changed-type", "new-required-field"})
    @DisplayName("ASSERT(No change to a published schema breaks its existing consumers) - the check can fail")
    void theCompatibilityCheckCanFail(String fixture) {
        assertThat(SchemaCompatibility.breakingChanges(releasedStudentAnswer(), fixture(fixture))).isNotEmpty();
    }

    @Test
    @DisplayName("ASSERT(No change to a published schema breaks its existing consumers) - an added optional field passes")
    void anAddedOptionalFieldIsCompatible() {
        assertThat(SchemaCompatibility.breakingChanges(releasedStudentAnswer(), fixture("added-optional-field"))).isEmpty();
    }

    @Test
    @DisplayName("ASSERT(No quantum publishes a shared-database channel)")
    void noSharedDatabaseChannel() {
        for (String database : List.of("test-db", "answers-db")) {
            assertThat(DataAdlTest.servicesUsing("database", database).stream()
                    .map(name -> Adl.service(name).quantum()).distinct()).as(database).hasSize(1);
        }
    }

    @Test
    @DisplayName("ASSERT(No quantum publishes a shared-library channel)")
    void noSharedLibraryChannel() throws Exception {
        new StaticCouplingAdlTest().noSharedLibrary();
    }

    // ---- the producers, driven through their real publish code with the broker stubbed ----

    private static Message publishedScheduledTest() {
        ScheduledTestMessage message = new ScheduledTestMessage(ScheduledTestMessage.CONTRACT_VERSION, "year5-math-a", 5,
                "Math", List.of(new ScheduledTestMessage.Question("q1", "6 x 7?", List.of("24", "42"), "42")));
        return capture(rabbit -> new ScheduledTestPublisher(rabbit).publish(message));
    }

    private static Message publishedStudentAnswer() {
        return capture(rabbit -> new AnswerPublisher(rabbit, Duration.ofSeconds(1)).publishConfirmed(
                new StudentAnswerMessage(1, "s-001", "t-1", "school-1", "year5-math-a", "q1", "42")));
    }

    private static Message publishedGradedAnswer() {
        return capture(rabbit -> new GradedAnswerPublisher(rabbit).publish(GradedAnswerMessage.of(
                new StudentAnswer(1, "s-001", "t-1", "school-1", "year5-math-a", "q1", "42"), true)));
    }

    /** Runs a producer against a stub RabbitTemplate that confirms, and returns the AMQP message it built. */
    private static Message capture(Consumer<RabbitTemplate> producer) {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        AtomicReference<Message> sent = new AtomicReference<>();
        doAnswer(call -> {
            Message raw = converter.toMessage(call.getArgument(2), new MessageProperties());
            sent.set(((MessagePostProcessor) call.getArgument(3)).postProcessMessage(raw));
            ((CorrelationData) call.getArgument(4)).getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).convertAndSend(anyString(), anyString(), any(Object.class), any(MessagePostProcessor.class),
                any(CorrelationData.class));
        producer.accept(rabbit);
        assertThat(sent.get()).as("the producer published a message").isNotNull();
        return sent.get();
    }

    private static void assertVersioned(Message message) {
        assertThat(message.getMessageProperties().<Object>getHeader("contract_version")).isEqualTo(1);
        assertThat(body(message).path("contract_version").asInt()).isEqualTo(1);
    }

    private static void assertValid(String contract, Message message) {
        JsonNode schemaNode = SchemaCompatibility.payloadSchema(Repo.yaml("contracts/asyncapi/" + contract + ".yaml"));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
                .getSchema(JSON.writeValueAsString(schemaNode), InputFormat.JSON);
        assertThat(schema.validate(body(message))).as("%s validates against its AsyncAPI payload", contract).isEmpty();
    }

    private static JsonNode body(Message message) {
        return JSON.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
    }

    private static JsonNode releasedStudentAnswer() {
        return SchemaCompatibility.payloadSchema(Repo.yaml("contracts/released/student-answer-v1.yaml"));
    }

    private static JsonNode fixture(String name) {
        return SchemaCompatibility.payloadSchema(Repo.yaml(
                "architecture-fitness/src/test/resources/compatibility-fixtures/" + name + ".yaml"));
    }
}
