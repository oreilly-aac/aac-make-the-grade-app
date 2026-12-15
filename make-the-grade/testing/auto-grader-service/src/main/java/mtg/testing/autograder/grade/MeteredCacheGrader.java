package mtg.testing.autograder.grade;

import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Auto Grade over the Question Answer Cache, metered by GRADE_DELAY_MS per answer. */
@Component
public class MeteredCacheGrader implements AutoGrade, AnswerKeys, GradingMeter {

    private final StringRedisTemplate cache;
    private final long gradeDelayMs;

    public MeteredCacheGrader(StringRedisTemplate cache, @Value("${mtg.grade-delay-ms:200}") long gradeDelayMs) {
        this.cache = cache;
        this.gradeDelayMs = gradeDelayMs;
    }

    @Override
    public boolean grade(String testId, String questionId, String answer) {
        meter();
        String key = answerKey(testId, questionId).orElseThrow(() -> new IllegalStateException(
                "no answer key in qa-cache for " + testId + "/" + questionId));
        return key.equals(answer);
    }

    @Override
    public Optional<String> answerKey(String testId, String questionId) {
        Object key = cache.opsForHash().get(AnswerKeyLayout.questionHash(testId, questionId),
                AnswerKeyLayout.ANSWER_KEY_FIELD);
        return Optional.ofNullable(key).map(String::valueOf);
    }

    @Override
    public void meter() {
        if (gradeDelayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(gradeDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
