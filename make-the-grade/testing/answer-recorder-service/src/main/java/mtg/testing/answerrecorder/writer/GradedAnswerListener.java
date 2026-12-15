package mtg.testing.answerrecorder.writer;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Answer Writer: consumes graded-answer and writes it to answers-db. The message is acknowledged
 * only after the write commits, so a crash redelivers it and the upsert absorbs the repeat.
 */
@Component
public class GradedAnswerListener {

    private final GradedAnswerRepository answers;
    private final Counter recorded;

    public GradedAnswerListener(GradedAnswerRepository answers, MeterRegistry meterRegistry) {
        this.answers = answers;
        this.recorded = Counter.builder("mtg.answers.recorded")
                .description("Graded answers written to answers-db, a retake's replacement included")
                .register(meterRegistry);
    }

    @RabbitListener(queues = "graded-answer")
    public void record(GradedAnswer graded, @Header(name = "contract_version", required = false) Integer version) {
        rejectUnknownVersion(version, graded);
        answers.upsert(graded.studentId(), graded.teacherId(), graded.schoolId(), graded.testId(),
                graded.questionId(), graded.answer(), Boolean.TRUE.equals(graded.correct()));
        recorded.increment();
    }

    static void rejectUnknownVersion(Integer headerVersion, GradedAnswer graded) {
        if (headerVersion == null || headerVersion != 1 || graded.contractVersion() == null
                || graded.contractVersion() != 1) {
            throw new AmqpRejectAndDontRequeueException("graded-answer contract_version " + headerVersion
                    + " is unknown to the Answer Recorder, which reads version 1");
        }
    }
}
