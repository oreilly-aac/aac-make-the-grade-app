package mtg.testing.testpublisher.loader;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The scheduled-test contract as the Test Publisher reads it (version 1). Its own record, not the
 * producer's class: the quanta share no library. Unknown fields are tolerated.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ScheduledTest(
        @JsonProperty("contract_version") Integer contractVersion,
        @JsonProperty("test_id") String testId,
        @JsonProperty("grade_level") int gradeLevel,
        @JsonProperty("title") String title,
        @JsonProperty("questions") List<Item> questions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(
            @JsonProperty("question_id") String questionId,
            @JsonProperty("text") String text,
            @JsonProperty("choices") List<String> choices,
            @JsonProperty("answer_key") String answerKey) {
    }
}
