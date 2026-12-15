package mtg.testing.testtaker.questions;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;

/** GET /next: the signed-in student's current question. */
public interface NextQuestionApi {

    @GetMapping("/next")
    ResponseEntity<Map<String, Object>> next(@RequestAttribute("student_id") String studentId,
                                             @RequestAttribute("sid") String sessionId,
                                             @RequestAttribute("grade_level") Integer gradeLevel);
}
