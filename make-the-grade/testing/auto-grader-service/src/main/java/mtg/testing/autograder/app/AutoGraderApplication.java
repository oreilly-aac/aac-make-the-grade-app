package mtg.testing.autograder.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * Auto Grader: consumes student-answer, grades it against the answer key in the Question Answer
 * Cache, and publishes graded-answer. Stateless beyond the cache, so it scales out to several
 * replicas; prefetch 1 shares a backlog evenly between them.
 */
@SpringBootApplication(scanBasePackages = "mtg.testing.autograder")
public class AutoGraderApplication {

    public static void main(String[] args) {
        SpringApplication.run(AutoGraderApplication.class, args);
    }

    @Bean
    MessageConverter answersAsJson() {
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter();
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }

    @Bean
    Declarables gradingTopology() {
        DirectExchange exchange = new DirectExchange("mtg.testing", true, false);
        Queue in = QueueBuilder.durable("student-answer").build();
        Queue out = QueueBuilder.durable("graded-answer").build();
        return new Declarables(exchange, in, out,
                org.springframework.amqp.core.BindingBuilder.bind(in).to(exchange).with("student-answer"),
                org.springframework.amqp.core.BindingBuilder.bind(out).to(exchange).with("graded-answer"));
    }

    @Bean
    ObservationPredicate dropActuatorTraces() {
        return (name, ctx) -> {
            if (!(ctx instanceof ServerRequestObservationContext serverContext)) {
                return true;
            }
            return !serverContext.getCarrier().getRequestURI().startsWith("/actuator");
        };
    }
}
