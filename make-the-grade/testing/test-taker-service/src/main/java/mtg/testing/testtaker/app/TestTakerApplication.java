package mtg.testing.testtaker.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Test Taker: serves questions from the Question Answer Cache, forward only, and returns the next
 * question only after the broker has confirmed the student's answer.
 */
@SpringBootApplication(scanBasePackages = "mtg.testing.testtaker")
public class TestTakerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TestTakerApplication.class, args);
    }
}
