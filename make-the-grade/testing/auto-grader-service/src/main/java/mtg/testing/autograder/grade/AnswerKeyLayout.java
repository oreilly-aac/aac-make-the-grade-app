package mtg.testing.autograder.grade;

/** The pinned cache layout: one hash per question with fields text, choices and answer_key. */
public interface AnswerKeyLayout {

    String ANSWER_KEY_FIELD = "answer_key";

    static String questionHash(String testId, String questionId) {
        return "mtg:test:" + testId + ":q:" + questionId;
    }
}
