package mtg.testing.autograder.grade;

/** The port Answer Capture depends on: right or wrong, against the key in the cache. */
public interface AutoGrade {

    /**
     * True when the answer equals the answer key for that student test and question.
     *
     * @throws IllegalStateException when the cache holds no key for it (the student test is not loaded)
     */
    boolean grade(String testId, String questionId, String answer);
}
