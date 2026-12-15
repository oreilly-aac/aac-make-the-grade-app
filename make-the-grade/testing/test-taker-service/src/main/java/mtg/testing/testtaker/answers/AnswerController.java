package mtg.testing.testtaker.answers;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Map;
import mtg.testing.testtaker.questions.QuestionDelivery;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /answer with {question_id, answer}. The answer must be for the student's current question
 * (forward only). It is published as a student-answer message, and the next question is returned
 * only after the broker has confirmed the publish.
 */
@RestController
public class AnswerController {

    public record Submission(@JsonProperty("question_id") String questionId, @JsonProperty("answer") String answer) {
    }

    private final QuestionDelivery delivery;
    private final AnswerPublisher publisher;
    private final Counter accepted;

    public AnswerController(QuestionDelivery delivery, AnswerPublisher publisher, MeterRegistry meters) {
        this.delivery = delivery;
        this.publisher = publisher;
        this.accepted = Counter.builder("mtg.answers.accepted")
                .description("Student answers the broker confirmed durable").register(meters);
    }

    @PostMapping("/answer")
    public ResponseEntity<Map<String, Object>> answer(@RequestBody Submission submission,
                                                      @RequestAttribute("student_id") String studentId,
                                                      @RequestAttribute("school_id") String schoolId,
                                                      @RequestAttribute("teacher_id") String teacherId,
                                                      @RequestAttribute("sid") String sessionId,
                                                      @RequestAttribute("grade_level") Integer gradeLevel) {
        Map<String, Object> current = delivery.current(studentId, sessionId, gradeLevel).orElse(null);
        String problem = AnswerRules.problemWith(submission.questionId(), submission.answer(), current);
        if (problem != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", problem, "current", currentOrNone(current)));
        }
        String testId = (String) current.get("test_id");
        publisher.publishConfirmed(new StudentAnswerMessage(StudentAnswerMessage.CONTRACT_VERSION, studentId,
                teacherId, schoolId, testId, submission.questionId(), submission.answer()));
        accepted.increment();
        return ResponseEntity.ok(delivery.advance(testId, studentId, sessionId, gradeLevel));
    }

    @ExceptionHandler(AnswerPublisher.AnswerNotDurableException.class)
    public ResponseEntity<Map<String, Object>> notDurable(AnswerPublisher.AnswerNotDurableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", e.getMessage() + ": submit the answer again"));
    }

    private static Object currentOrNone(Map<String, Object> current) {
        return current == null ? List.of() : current;
    }
}
