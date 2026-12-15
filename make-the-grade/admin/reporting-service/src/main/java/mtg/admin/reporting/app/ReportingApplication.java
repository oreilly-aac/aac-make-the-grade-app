package mtg.admin.reporting.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/**
 * Reporting: student, teacher, school and question reports computed from the Student Answers
 * Database. The Admin UI reaches it through admin-gateway, the ADL's one synchronous hop.
 */
@SpringBootApplication(scanBasePackages = "mtg.admin.reporting")
public class ReportingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReportingApplication.class, args);
    }

    @Bean
    static ObservationPredicate actuatorIsNotTraced() {
        return (observationName, observed) -> {
            if (observed instanceof ServerRequestObservationContext http) {
                return !http.getCarrier().getRequestURI().startsWith("/actuator");
            }
            return true;
        };
    }
}
