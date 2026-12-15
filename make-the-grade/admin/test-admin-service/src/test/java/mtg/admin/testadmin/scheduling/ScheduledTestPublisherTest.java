package mtg.admin.testadmin.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import mtg.admin.testadmin.maintenance.TestView;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class ScheduledTestPublisherTest {

    private static final TestView MATH = new TestView() {
        @Override
        public String getTestId() {
            return "year5-math-a";
        }

        @Override
        public String getTitle() {
            return "Math";
        }

        @Override
        public int getGradeLevel() {
            return 5;
        }

        @Override
        public String getQuestionsJson() {
            return "[{\"question_id\":\"q1\",\"text\":\"6 x 7?\",\"choices\":[\"24\",\"42\"],\"answer_key\":\"42\"}]";
        }
    };

    @Test
    void theWholeStudentTestBecomesOneVersionedMessage() {
        ScheduledTestMessage message = new ScheduledTestPublisher(mock(RabbitTemplate.class)).toMessage(MATH);
        assertThat(message.contractVersion()).isEqualTo(1);
        assertThat(message.testId()).isEqualTo("year5-math-a");
        assertThat(message.gradeLevel()).isEqualTo(5);
        assertThat(message.questions()).singleElement().satisfies(q -> {
            assertThat(q.answerKey()).isEqualTo("42");
            assertThat(q.choices()).containsExactly("24", "42");
        });
    }
}
