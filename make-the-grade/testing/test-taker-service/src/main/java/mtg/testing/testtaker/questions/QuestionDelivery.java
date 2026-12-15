package mtg.testing.testtaker.questions;

import java.util.Map;
import java.util.Optional;

/**
 * The port Answer Submission depends on. A delivery is a JSON-ready map: status "question" with
 * test_id, question_id, number, total, text and choices, or status "finished" with test_id and total.
 * Empty when no student test has been published for the school year yet.
 */
public interface QuestionDelivery {

    String STATUS = "status";
    String QUESTION = "question";
    String FINISHED = "finished";

    Optional<Map<String, Object>> current(String studentId, String sessionId, int gradeLevel);

    /** Advances past the question the student just answered and returns what comes next. */
    Map<String, Object> advance(String testId, String studentId, String sessionId, int gradeLevel);
}
