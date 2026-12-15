package mtg.testing.studentsignin.app;

import io.micrometer.observation.ObservationPredicate;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/** Student Sign-in: validates a student against the hardcoded roster. It reads no database. */
@SpringBootApplication(scanBasePackages = "mtg.testing.studentsignin")
public class StudentSigninApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudentSigninApplication.class, args);
    }

    @Bean
    public ObservationPredicate ignoreProbeAndScrapeRequests() {
        return (name, context) -> {
            boolean probe = context instanceof ServerRequestObservationContext server
                    && server.getCarrier().getRequestURI().startsWith("/actuator");
            return !probe;
        };
    }
}
