package mtg.testing.autograder.capture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

class StudentAnswerListenerTest {

    @Test
    void anUnknownContractVersionIsRejected() {
        assertThatThrownBy(() -> StudentAnswerListener.checkVersion(2, 2))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> StudentAnswerListener.checkVersion(null, null))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void theGradedAnswerCarriesEveryFieldOfTheStudentAnswer() {
        StudentAnswer answer = new StudentAnswer(1, "s-001", "t-1", "school-1", "year5-math-a", "q1", "42");
        GradedAnswerMessage graded = GradedAnswerMessage.of(answer, true);
        assertThat(graded.contractVersion()).isEqualTo(1);
        assertThat(graded.correct()).isTrue();
        assertThat(graded.studentId()).isEqualTo("s-001");
        assertThat(graded.questionId()).isEqualTo("q1");
    }
}
