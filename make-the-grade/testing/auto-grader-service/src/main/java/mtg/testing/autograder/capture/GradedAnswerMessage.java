package mtg.testing.autograder.capture;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The graded-answer contract, version 1 (contracts/asyncapi/graded-answer.yaml), owned by the Auto Grader. */
public record GradedAnswerMessage(
        @JsonProperty("contract_version") int contractVersion,
        @JsonProperty("student_id") String studentId,
        @JsonProperty("teacher_id") String teacherId,
        @JsonProperty("school_id") String schoolId,
        @JsonProperty("test_id") String testId,
        @JsonProperty("question_id") String questionId,
        @JsonProperty("answer") String answer,
        @JsonProperty("correct") boolean correct) {

    public static final int CONTRACT_VERSION = 1;

    public static GradedAnswerMessage of(StudentAnswer answer, boolean correct) {
        return new GradedAnswerMessage(CONTRACT_VERSION, answer.studentId(), answer.teacherId(), answer.schoolId(),
                answer.testId(), answer.questionId(), answer.answer(), correct);
    }
}
