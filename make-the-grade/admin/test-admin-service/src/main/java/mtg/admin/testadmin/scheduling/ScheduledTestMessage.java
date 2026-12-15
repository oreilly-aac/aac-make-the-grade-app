package mtg.admin.testadmin.scheduling;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The scheduled-test contract, version 1 (contracts/asyncapi/scheduled-test.yaml). This service owns
 * its own copy of the record: no library is shared between the quanta.
 */
public record ScheduledTestMessage(
        @JsonProperty("contract_version") int contractVersion,
        @JsonProperty("test_id") String testId,
        @JsonProperty("grade_level") int gradeLevel,
        @JsonProperty("title") String title,
        @JsonProperty("questions") List<Question> questions) {

    public static final int CONTRACT_VERSION = 1;

    public record Question(
            @JsonProperty("question_id") String questionId,
            @JsonProperty("text") String text,
            @JsonProperty("choices") List<String> choices,
            @JsonProperty("answer_key") String answerKey) {
    }
}
