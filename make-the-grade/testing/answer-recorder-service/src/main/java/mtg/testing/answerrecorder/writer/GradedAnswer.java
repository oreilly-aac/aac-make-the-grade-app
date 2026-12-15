package mtg.testing.answerrecorder.writer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The graded-answer contract as the Answer Recorder reads it (version 1); unknown fields tolerated. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GradedAnswer(
        @JsonProperty("contract_version") Integer contractVersion,
        @JsonProperty("student_id") String studentId,
        @JsonProperty("teacher_id") String teacherId,
        @JsonProperty("school_id") String schoolId,
        @JsonProperty("test_id") String testId,
        @JsonProperty("question_id") String questionId,
        @JsonProperty("answer") String answer,
        @JsonProperty("correct") Boolean correct) {
}
