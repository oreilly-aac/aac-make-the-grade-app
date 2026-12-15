package mtg.testing.autograder.grade;

/**
 * The deliberate per-answer cost of grading (GRADE_DELAY_MS). A laptop runs 100 students, not the
 * kata's 200,000, so one grader is slowed until 100 students outrun it the way 200,000 would outrun
 * a real grading tier, and scaling out visibly matters.
 */
public interface GradingMeter {

    void meter();
}
