package mtg.testing.autograder.capture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The student-answer contract as the Auto Grader reads it (version 1); unknown fields tolerated. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StudentAnswer(
        @JsonProperty("contract_version") Integer contractVersion,
        @JsonProperty("student_id") String studentId,
        @JsonProperty("teacher_id") String teacherId,
        @JsonProperty("school_id") String schoolId,
        @JsonProperty("test_id") String testId,
        @JsonProperty("question_id") String questionId,
        @JsonProperty("answer") String answer) {
}
