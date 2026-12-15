package mtg.testing.testtaker.questions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Question Delivery over the Question Answer Cache (Valkey). It reads no database. */
@Component
public class ValkeyQuestionDelivery implements QuestionDelivery, PositionTracker, ActiveTests {

    /** KEYS[1] position, KEYS[2] session; ARGV[1] the caller's session id. One round trip, atomic. */
    private static final RedisScript<Long> POSITION_FOR_SESSION = RedisScript.of("""
            if redis.call('GET', KEYS[2]) ~= ARGV[1] then
              redis.call('SET', KEYS[2], ARGV[1])
              redis.call('SET', KEYS[1], '0')
              return 0
            end
            return tonumber(redis.call('GET', KEYS[1]) or '0')
            """, Long.class);

    private final StringRedisTemplate cache;
    private final JsonMapper json = JsonMapper.builder().build();

    public ValkeyQuestionDelivery(StringRedisTemplate cache) {
        this.cache = cache;
    }

    @Override
    public Optional<String> activeTest(int gradeLevel) {
        return Optional.ofNullable(cache.opsForValue().get(QuestionCacheKeys.activeTest(gradeLevel)));
    }

    @Override
    public long position(String testId, String studentId, String sessionId) {
        Long position = cache.execute(POSITION_FOR_SESSION, List.of(
                QuestionCacheKeys.position(testId, studentId), QuestionCacheKeys.session(testId, studentId)), sessionId);
        return position == null ? 0 : position;
    }

    @Override
    public long advance(String testId, String studentId) {
        Long position = cache.opsForValue().increment(QuestionCacheKeys.position(testId, studentId));
        return position == null ? 0 : position;
    }

    @Override
    public Optional<Map<String, Object>> current(String studentId, String sessionId, int gradeLevel) {
        return activeTest(gradeLevel).map(testId -> deliver(testId, position(testId, studentId, sessionId)));
    }

    @Override
    public Map<String, Object> advance(String testId, String studentId, String sessionId, int gradeLevel) {
        return deliver(testId, advance(testId, studentId));
    }

    private Map<String, Object> deliver(String testId, long position) {
        Long total = cache.opsForList().size(QuestionCacheKeys.questionList(testId));
        long count = total == null ? 0 : total;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("test_id", testId);
        out.put("total", count);
        if (position >= count) {
            out.put(STATUS, FINISHED);
            return out;
        }
        String questionId = cache.opsForList().index(QuestionCacheKeys.questionList(testId), position);
        Map<Object, Object> question = cache.opsForHash().entries(QuestionCacheKeys.question(testId, questionId));
        out.put(STATUS, QUESTION);
        out.put("question_id", questionId);
        out.put("number", position + 1);
        out.put("text", question.get("text"));
        out.put("choices", List.of(json.readValue(String.valueOf(question.get("choices")), String[].class)));
        return out;
    }
}
