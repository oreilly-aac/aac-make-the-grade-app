package mtg.admin.adminsignin.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/** Admin Sign-in: authenticates the administrators seeded in the Test Database. */
@SpringBootApplication(scanBasePackages = "mtg.admin.adminsignin")
@AutoConfigurationPackage(basePackages = "mtg.admin.adminsignin")
public class AdminSigninApplication {

    public static void main(String[] args) {
        SpringApplication.run(AdminSigninApplication.class, args);
    }

    /** Probe and scrape traffic is not traced. */
    @Bean
    ObservationPredicate noActuatorSpans() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext request
                && request.getCarrier().getRequestURI().startsWith("/actuator"));
    }
}
