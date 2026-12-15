package mtg.testing.autograder.capture;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import mtg.testing.autograder.grade.AutoGrade;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/** Answer Capture: consumes student-answer, grades it, publishes graded-answer. */
@Component
public class StudentAnswerListener {

    static final int SUPPORTED_VERSION = 1;

    private final AutoGrade autoGrade;
    private final GradedAnswerPublisher publisher;
    private final Counter graded;

    public StudentAnswerListener(AutoGrade autoGrade, GradedAnswerPublisher publisher, MeterRegistry registry) {
        this.autoGrade = autoGrade;
        this.publisher = publisher;
        this.graded = Counter.builder("mtg.answers.graded")
                .description("Student answers graded and published as graded-answer").register(registry);
    }

    @RabbitListener(queues = "student-answer")
    public void onStudentAnswer(StudentAnswer answer,
                                @Header(name = "contract_version", required = false) Integer version) {
        checkVersion(version, answer.contractVersion());
        boolean correct = gradeOrBackOff(answer);
        publisher.publish(GradedAnswerMessage.of(answer, correct));
        graded.increment();
    }

    /** A missing answer key is requeued, after a pause so the redelivery does not spin. */
    private boolean gradeOrBackOff(StudentAnswer answer) {
        try {
            return autoGrade.grade(answer.testId(), answer.questionId(), answer.answer());
        } catch (IllegalStateException missingKey) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw missingKey;
        }
    }

    static void checkVersion(Integer header, Integer field) {
        boolean known = header != null && header == SUPPORTED_VERSION && field != null && field == SUPPORTED_VERSION;
        if (!known) {
            throw new AmqpRejectAndDontRequeueException("student-answer contract_version " + header
                    + " is not one this Auto Grader knows (" + SUPPORTED_VERSION + ")");
        }
    }
}
