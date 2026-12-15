package mtg.testing.testtaker.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * testing-broker topology for the student-answer channel. Only a MessageConverter bean is defined:
 * Boot's auto-configured RabbitTemplate keeps its ObservationRegistry, so every publish carries
 * the W3C traceparent of the request that made it.
 */
@Configuration
public class TestingBrokerConfig {

    @Bean
    MessageConverter studentAnswerJson() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    Declarables studentAnswerChannel() {
        DirectExchange testing = new DirectExchange("mtg.testing", true, false);
        Queue studentAnswer = new Queue("student-answer", true, false, false);
        return new Declarables(testing, studentAnswer,
                new Binding("student-answer", Binding.DestinationType.QUEUE, "mtg.testing", "student-answer", null));
    }

    @Bean
    ObservationPredicate onlyBusinessRequests() {
        return (name, context) -> context instanceof ServerRequestObservationContext incoming
                ? !incoming.getCarrier().getRequestURI().startsWith("/actuator")
                : true;
    }
}
