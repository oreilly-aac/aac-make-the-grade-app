package mtg.testing.testtaker.answers;

import java.util.Collection;
import java.util.Map;
import mtg.testing.testtaker.questions.QuestionDelivery;

/** Forward only: an answer is accepted for the current question and must be one of its choices. */
final class AnswerRules {

    private AnswerRules() {
    }

    /** Null when the submission is acceptable, otherwise the reason it is not. */
    static String problemWith(String questionId, String answer, Map<String, Object> current) {
        if (current == null) {
            return "no student test has been published for this school year yet";
        }
        if (!QuestionDelivery.QUESTION.equals(current.get(QuestionDelivery.STATUS))) {
            return "the student test is finished";
        }
        if (questionId == null || !questionId.equals(current.get("question_id"))) {
            return "answers are accepted only for the current question " + current.get("question_id");
        }
        return isChoice(answer, current.get("choices")) ? null : "the answer is not one of the choices";
    }

    private static boolean isChoice(String answer, Object choices) {
        return answer != null && choices instanceof Collection<?> options && options.contains(answer);
    }
}
