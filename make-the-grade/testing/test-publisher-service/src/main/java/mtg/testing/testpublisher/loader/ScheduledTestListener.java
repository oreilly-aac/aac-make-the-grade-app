package mtg.testing.testpublisher.loader;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/** Consumes scheduled-test from admin-broker. A message of an unknown contract version is rejected. */
@Component
public class ScheduledTestListener {

    static final int KNOWN_VERSION = 1;
    private static final Logger LOG = LoggerFactory.getLogger(ScheduledTestListener.class);

    private final CacheLoader loader;
    private final Counter published;

    public ScheduledTestListener(CacheLoader loader, MeterRegistry meters) {
        this.loader = loader;
        this.published = Counter.builder("mtg.tests.published")
                .description("Scheduled tests loaded into the Question Answer Cache").register(meters);
    }

    @RabbitListener(queues = "scheduled-test")
    public void onScheduledTest(ScheduledTest test,
                                @Header(name = "contract_version", required = false) Integer headerVersion) {
        requireKnownVersion(headerVersion, test.contractVersion());
        loader.load(test);
        published.increment();
        LOG.info("Loaded student test {} ({} questions) for school year {} into qa-cache",
                test.testId(), test.questions().size(), test.gradeLevel());
    }

    static void requireKnownVersion(Integer headerVersion, Integer fieldVersion) {
        if (!Integer.valueOf(KNOWN_VERSION).equals(headerVersion) || !Integer.valueOf(KNOWN_VERSION).equals(fieldVersion)) {
            throw new AmqpRejectAndDontRequeueException(
                    "unknown scheduled-test contract_version " + headerVersion + "/" + fieldVersion);
        }
    }
}
