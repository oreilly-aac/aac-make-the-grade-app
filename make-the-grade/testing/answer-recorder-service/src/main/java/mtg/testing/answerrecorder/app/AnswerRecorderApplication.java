package mtg.testing.answerrecorder.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Answer Recorder: a Testing-domain service that sits in the Administration Quantum with the
 * database it writes. It reads graded-answer from testing-broker (the second edge between the
 * quanta) and is the only writer of the Student Answers Database.
 */
@SpringBootApplication(scanBasePackages = "mtg.testing.answerrecorder")
@AutoConfigurationPackage(basePackages = "mtg.testing.answerrecorder")
public class AnswerRecorderApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnswerRecorderApplication.class, args);
    }
}
