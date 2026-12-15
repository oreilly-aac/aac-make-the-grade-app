package mtg.testing.testtaker.answers;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The student-answer contract, version 1 (contracts/asyncapi/student-answer.yaml), owned by the Test Taker. */
public record StudentAnswerMessage(
        @JsonProperty("contract_version") int contractVersion,
        @JsonProperty("student_id") String studentId,
        @JsonProperty("teacher_id") String teacherId,
        @JsonProperty("school_id") String schoolId,
        @JsonProperty("test_id") String testId,
        @JsonProperty("question_id") String questionId,
        @JsonProperty("answer") String answer) {

    public static final int CONTRACT_VERSION = 1;
}
