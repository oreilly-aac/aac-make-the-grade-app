package mtg.testing.testtaker.questions;

/** The pinned layout of the Question Answer Cache, as Question Delivery reads and tracks it. */
public interface QuestionCacheKeys {

    static String activeTest(int gradeLevel) {
        return "mtg:grade:" + gradeLevel + ":active-test";
    }

    static String questionList(String testId) {
        return "mtg:test:" + testId + ":questions";
    }

    static String question(String testId, String questionId) {
        return "mtg:test:" + testId + ":q:" + questionId;
    }

    /** A student's position, written only by the Test Taker. */
    static String position(String testId, String studentId) {
        return "mtg:test:" + testId + ":student:" + studentId + ":position";
    }

    /** The sign-in session the position belongs to; a new sign-in starts the student test over. */
    static String session(String testId, String studentId) {
        return "mtg:test:" + testId + ":student:" + studentId + ":session";
    }
}
