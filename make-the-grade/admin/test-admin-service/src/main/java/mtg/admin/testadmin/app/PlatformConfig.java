package mtg.admin.testadmin.app;

import io.micrometer.observation.ObservationPredicate;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * Wiring: the education authority's clock, the admin-broker topology this service publishes to,
 * the JSON message converter (Boot's own RabbitTemplate picks it up and keeps its observation),
 * and the predicate that keeps actuator traffic out of the traces.
 */
@Configuration
public class PlatformConfig {

    @Bean
    Clock authorityClock(@Value("${mtg.time-zone:UTC}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    MessageConverter jsonMessages() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    Declarables adminBrokerTopology() {
        DirectExchange exchange = new DirectExchange("mtg.admin", true, false);
        Queue scheduledTest = new Queue("scheduled-test", true);
        Binding binding = BindingBuilder.bind(scheduledTest).to(exchange).with("scheduled-test");
        return new Declarables(exchange, scheduledTest, binding);
    }

    @Bean
    ObservationPredicate skipActuatorObservations() {
        return (name, ctx) -> !(ctx instanceof ServerRequestObservationContext server
                && server.getCarrier().getRequestURI().startsWith("/actuator"));
    }
}
