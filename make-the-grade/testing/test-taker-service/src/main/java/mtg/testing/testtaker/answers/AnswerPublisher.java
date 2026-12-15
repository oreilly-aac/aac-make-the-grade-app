package mtg.testing.testtaker.answers;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Publishes a student answer to testing-broker as a persistent message and blocks until the broker
 * confirms it (publisher confirms). That wait is the "no answer is lost" rule: the answer is
 * durable before the student moves on.
 */
@Component
public class AnswerPublisher {

    private final RabbitTemplate rabbit;
    private final Duration confirmTimeout;

    public AnswerPublisher(RabbitTemplate rabbit, @Value("${mtg.confirm-timeout:PT5S}") Duration confirmTimeout) {
        this.rabbit = rabbit;
        this.confirmTimeout = confirmTimeout;
    }

    public void publishConfirmed(StudentAnswerMessage answer) {
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.convertAndSend("mtg.testing", "student-answer", answer, message -> {
            message.getMessageProperties().setHeader("contract_version", StudentAnswerMessage.CONTRACT_VERSION);
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
        }, correlation);
        CorrelationData.Confirm confirm = await(correlation);
        if (!confirm.ack() || correlation.getReturned() != null) {
            throw new AnswerNotDurableException("testing-broker refused the answer: " + confirm.reason());
        }
    }

    private CorrelationData.Confirm await(CorrelationData correlation) {
        try {
            return correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AnswerNotDurableException("interrupted before the broker confirmed the answer");
        } catch (ExecutionException | TimeoutException e) {
            throw new AnswerNotDurableException("testing-broker did not confirm the answer in time");
        }
    }

    /** The answer is not known to be durable: the student must submit it again. */
    public static class AnswerNotDurableException extends RuntimeException {
        public AnswerNotDurableException(String message) {
            super(message);
        }
    }
}
