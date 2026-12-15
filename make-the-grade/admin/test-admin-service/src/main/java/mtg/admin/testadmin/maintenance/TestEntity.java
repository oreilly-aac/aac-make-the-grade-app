package mtg.admin.testadmin.maintenance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "student_tests")
public class TestEntity implements TestView {

    @Id
    @Column(name = "test_id")
    private String testId;

    private String title;

    @Column(name = "grade_level")
    private int gradeLevel;

    @Column(name = "questions", columnDefinition = "text")
    private String questionsJson;

    protected TestEntity() {
    }

    @Override
    public String getTestId() {
        return testId;
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public int getGradeLevel() {
        return gradeLevel;
    }

    @Override
    public String getQuestionsJson() {
        return questionsJson;
    }
}
