package mtg.testing.testtaker.questions;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NextQuestionController implements NextQuestionApi {

    private final QuestionDelivery delivery;

    public NextQuestionController(QuestionDelivery delivery) {
        this.delivery = delivery;
    }

    @Override
    public ResponseEntity<Map<String, Object>> next(String studentId, String sessionId, Integer gradeLevel) {
        return delivery.current(studentId, sessionId, gradeLevel)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                        "status", "waiting",
                        "error", "no student test has been published for school year " + gradeLevel
                                + " yet: an administrator starts the test day")));
    }
}
