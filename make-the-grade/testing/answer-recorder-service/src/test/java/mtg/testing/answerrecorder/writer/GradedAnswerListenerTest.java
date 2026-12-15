package mtg.testing.answerrecorder.writer;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

class GradedAnswerListenerTest {

    private static GradedAnswer graded(Integer version) {
        return new GradedAnswer(version, "s-001", "t-1", "school-1", "year5-math-a", "q1", "42", true);
    }

    @Test
    void versionOneIsRecorded() {
        assertThatCode(() -> GradedAnswerListener.rejectUnknownVersion(1, graded(1))).doesNotThrowAnyException();
    }

    @Test
    void anUnknownVersionIsRejected() {
        assertThatThrownBy(() -> GradedAnswerListener.rejectUnknownVersion(2, graded(2)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> GradedAnswerListener.rejectUnknownVersion(1, graded(null)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}
