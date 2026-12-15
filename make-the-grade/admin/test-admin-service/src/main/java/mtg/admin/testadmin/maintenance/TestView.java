package mtg.admin.testadmin.maintenance;

/** A student test as Test Maintenance keeps it: questions, choices and answer keys as one JSON array. */
public interface TestView {

    String getTestId();

    String getTitle();

    int getGradeLevel();

    /** JSON array of {question_id, text, choices, answer_key} in presentation order. */
    String getQuestionsJson();
}
