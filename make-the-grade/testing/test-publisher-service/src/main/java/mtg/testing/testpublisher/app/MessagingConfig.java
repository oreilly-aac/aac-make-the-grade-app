package mtg.testing.testpublisher.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/** The consumer side of admin-broker's topology, declared idempotently so start order does not matter. */
@Configuration
public class MessagingConfig {

    @Bean
    public MessageConverter scheduledTestConverter() {
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }

    @Bean
    public Declarables scheduledTestQueue() {
        var exchange = new DirectExchange("mtg.admin", true, false);
        var queue = QueueBuilder.durable("scheduled-test").build();
        return new Declarables(exchange, queue, BindingBuilder.bind(queue).to(exchange).with("scheduled-test"));
    }

    @Bean
    public ObservationPredicate notActuator() {
        return (name, ctx) -> !(ctx instanceof ServerRequestObservationContext req)
                || !req.getCarrier().getRequestURI().startsWith("/actuator");
    }
}
