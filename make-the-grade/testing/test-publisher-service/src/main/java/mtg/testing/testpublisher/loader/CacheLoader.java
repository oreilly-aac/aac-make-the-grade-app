package mtg.testing.testpublisher.loader;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes a scheduled test into the Question Answer Cache, the only writer of question and answer
 * key entries. Layout (read by the Test Taker, the Auto Grader and the fitness grade check):
 * mtg:test:{test_id}:q:{question_id} hash {text, choices (JSON array), answer_key};
 * mtg:test:{test_id}:questions list of question ids in order;
 * mtg:test:{test_id}:meta hash; mtg:grade:{grade_level}:active-test the test being served.
 * Idempotent: loading the same student test again overwrites the same keys.
 */
@Component
public class CacheLoader {

    private final StringRedisTemplate redis;
    private final JsonMapper json = JsonMapper.builder().build();

    public CacheLoader(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public static String questionKey(String testId, String questionId) {
        return "mtg:test:" + testId + ":q:" + questionId;
    }

    public static String questionListKey(String testId) {
        return "mtg:test:" + testId + ":questions";
    }

    public static String activeTestKey(int gradeLevel) {
        return "mtg:grade:" + gradeLevel + ":active-test";
    }

    public void load(ScheduledTest test) {
        redis.execute(new SessionCallback<List<Object>>() {
            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public List<Object> execute(RedisOperations operations) throws DataAccessException {
                operations.multi();
                write((RedisOperations<String, String>) operations, test);
                return operations.exec();
            }
        });
    }

    private void write(RedisOperations<String, String> ops, ScheduledTest test) {
        String listKey = questionListKey(test.testId());
        ops.delete(listKey);
        for (ScheduledTest.Item item : test.questions()) {
            ops.opsForHash().putAll(questionKey(test.testId(), item.questionId()), Map.of(
                    "text", item.text(),
                    "choices", json.writeValueAsString(item.choices()),
                    "answer_key", item.answerKey()));
            ops.opsForList().rightPush(listKey, item.questionId());
        }
        ops.opsForHash().putAll("mtg:test:" + test.testId() + ":meta", Map.of(
                "title", String.valueOf(test.title()),
                "grade_level", Integer.toString(test.gradeLevel()),
                "question_count", Integer.toString(test.questions().size()),
                "published_at", Instant.now().toString()));
        ops.opsForValue().set(activeTestKey(test.gradeLevel()), test.testId());
    }
}
