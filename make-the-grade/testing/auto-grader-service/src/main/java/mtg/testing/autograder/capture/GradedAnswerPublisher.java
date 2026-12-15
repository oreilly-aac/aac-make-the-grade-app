package mtg.testing.autograder.capture;

import java.util.concurrent.TimeUnit;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes graded-answer to testing-broker and waits for the confirm, so the student-answer is
 * acknowledged only once its grade is durable. Called inside the listener, so the publish span is
 * a child of the consume span and the answer stays ONE trace.
 */
@Component
public class GradedAnswerPublisher {

    private final RabbitTemplate rabbit;

    public GradedAnswerPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public void publish(GradedAnswerMessage graded) {
        CorrelationData confirmation = new CorrelationData();
        rabbit.convertAndSend("mtg.testing", "graded-answer", graded, msg -> {
            msg.getMessageProperties().setHeader("contract_version", GradedAnswerMessage.CONTRACT_VERSION);
            return msg;
        }, confirmation);
        boolean durable;
        try {
            durable = confirmation.getFuture().get(10, TimeUnit.SECONDS).ack() && confirmation.getReturned() == null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            durable = false;
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            durable = false;
        }
        if (!durable) {
            throw new AmqpException("graded-answer was not confirmed; the student-answer will be redelivered");
        }
    }
}
