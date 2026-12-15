package mtg.testing.answerrecorder.writer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** One row per student, student test and question: the student's latest answer and its grade. */
@Entity
@Table(name = "graded_answers",
        uniqueConstraints = @UniqueConstraint(columnNames = {"student_id", "test_id", "question_id"}))
public class GradedAnswerRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private String studentId;

    @Column(name = "teacher_id", nullable = false)
    private String teacherId;

    @Column(name = "school_id", nullable = false)
    private String schoolId;

    @Column(name = "test_id", nullable = false)
    private String testId;

    @Column(name = "question_id", nullable = false)
    private String questionId;

    @Column(nullable = false)
    private String answer;

    @Column(nullable = false)
    private boolean correct;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected GradedAnswerRow() {
    }

    public Long getId() {
        return id;
    }

    public String getStudentId() {
        return studentId;
    }

    public boolean isCorrect() {
        return correct;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
