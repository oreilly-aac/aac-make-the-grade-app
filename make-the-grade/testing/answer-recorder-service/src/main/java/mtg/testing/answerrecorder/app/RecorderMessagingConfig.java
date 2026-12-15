package mtg.testing.answerrecorder.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

@Configuration
public class RecorderMessagingConfig {

    @Bean
    public MessageConverter gradedAnswerReader() {
        var reader = new JacksonJsonMessageConverter();
        reader.setAlwaysConvertToInferredType(true);
        return reader;
    }

    @Bean
    public Declarables gradedAnswerQueue() {
        DirectExchange mtgTesting = new DirectExchange("mtg.testing", true, false);
        Queue graded = new Queue("graded-answer", true);
        Binding route = BindingBuilder.bind(graded).to(mtgTesting).with("graded-answer");
        return new Declarables(new Declarable[] {mtgTesting, graded, route});
    }

    @Bean
    public ObservationPredicate withoutActuator() {
        return (observation, context) -> !(context instanceof ServerRequestObservationContext web)
                || !web.getCarrier().getRequestURI().startsWith("/actuator");
    }
}
