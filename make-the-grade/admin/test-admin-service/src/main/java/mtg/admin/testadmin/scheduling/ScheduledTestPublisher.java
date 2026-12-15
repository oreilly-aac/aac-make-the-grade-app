package mtg.admin.testadmin.scheduling;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import mtg.admin.testadmin.maintenance.TestView;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes the entire student test, questions and answer keys included, as ONE scheduled-test message
 * to the Administration Broker, and returns only once the broker has confirmed it.
 */
@Component
public class ScheduledTestPublisher {

    static final String EXCHANGE = "mtg.admin";
    static final String ROUTING_KEY = "scheduled-test";

    private final RabbitTemplate rabbit;
    private final JsonMapper json = JsonMapper.builder().build();

    public ScheduledTestPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public ScheduledTestMessage toMessage(TestView test) {
        List<ScheduledTestMessage.Question> questions = json.readValue(test.getQuestionsJson(),
                new TypeReference<List<ScheduledTestMessage.Question>>() { });
        return new ScheduledTestMessage(ScheduledTestMessage.CONTRACT_VERSION, test.getTestId(),
                test.getGradeLevel(), test.getTitle(), questions);
    }

    public void publish(ScheduledTestMessage message) {
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        rabbit.convertAndSend(EXCHANGE, ROUTING_KEY, message, amqp -> {
            amqp.getMessageProperties().setHeader("contract_version", ScheduledTestMessage.CONTRACT_VERSION);
            amqp.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return amqp;
        }, correlation);
        awaitConfirm(correlation);
    }

    private static void awaitConfirm(CorrelationData correlation) {
        try {
            CorrelationData.Confirm confirm = correlation.getFuture().get(10, TimeUnit.SECONDS);
            if (!confirm.ack() || correlation.getReturned() != null) {
                throw new IllegalStateException("admin-broker did not accept the scheduled test");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted waiting for the broker", e);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException("admin-broker did not confirm the scheduled test", e);
        }
    }
}
