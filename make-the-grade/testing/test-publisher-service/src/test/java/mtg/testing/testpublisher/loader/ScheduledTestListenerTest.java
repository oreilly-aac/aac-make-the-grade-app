package mtg.testing.testpublisher.loader;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

class ScheduledTestListenerTest {

    @Test
    void acceptsVersionOne() {
        assertThatCode(() -> ScheduledTestListener.requireKnownVersion(1, 1)).doesNotThrowAnyException();
    }

    @Test
    void rejectsAnUnknownVersion() {
        assertThatThrownBy(() -> ScheduledTestListener.requireKnownVersion(2, 2))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> ScheduledTestListener.requireKnownVersion(null, 1))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void cacheKeysFollowThePinnedLayout() {
        org.assertj.core.api.Assertions.assertThat(CacheLoader.questionKey("year5-math-a", "q1"))
                .isEqualTo("mtg:test:year5-math-a:q:q1");
        org.assertj.core.api.Assertions.assertThat(CacheLoader.questionListKey("year5-math-a"))
                .isEqualTo("mtg:test:year5-math-a:questions");
    }
}
