package mtg.testing.testpublisher.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Test Publisher: reads the scheduled test from the Administration Broker (one of the two edges
 * between the quanta) and fills the Question Answer Cache with it.
 */
@SpringBootApplication(scanBasePackages = "mtg.testing.testpublisher")
public class TestPublisherApplication {

    public static void main(String[] args) {
        SpringApplication.run(TestPublisherApplication.class, args);
    }
}
