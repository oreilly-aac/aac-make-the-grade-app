package mtg.testing.autograder.grade;

import java.util.Optional;

/** Answer keys as the Test Publisher wrote them into the Question Answer Cache. */
public interface AnswerKeys {

    Optional<String> answerKey(String testId, String questionId);
}
