package mtg.testing.testtaker.answers;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AnswerRulesTest {

    private final Map<String, Object> current = Map.of("status", "question", "test_id", "year5-math-a",
            "question_id", "q2", "choices", List.of("7", "10", "12", "16"));

    @Test
    void acceptsAChoiceForTheCurrentQuestion() {
        assertThat(AnswerRules.problemWith("q2", "12", current)).isNull();
    }

    @Test
    void forwardOnlyRejectsAnyOtherQuestion() {
        assertThat(AnswerRules.problemWith("q1", "42", current)).contains("current question q2");
    }

    @Test
    void rejectsAnAnswerThatIsNotAChoiceOrAFinishedTest() {
        assertThat(AnswerRules.problemWith("q2", "13", current)).contains("not one of the choices");
        assertThat(AnswerRules.problemWith("q5", "True", Map.of("status", "finished"))).contains("finished");
        assertThat(AnswerRules.problemWith("q1", "42", null)).contains("no student test");
    }
}
