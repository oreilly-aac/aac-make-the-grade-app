package mtg.testing.answerrecorder.writer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface GradedAnswerRepository extends JpaRepository<GradedAnswerRow, Long> {

    /**
     * Upsert on (student_id, test_id, question_id): a retake replaces the earlier answer, every graded
     * answer is a real write, and a redelivered message rewrites the same values without a duplicate.
     */
    @Modifying
    @Transactional
    @Query(nativeQuery = true, value = """
            INSERT INTO graded_answers
                (student_id, teacher_id, school_id, test_id, question_id, answer, correct, recorded_at)
            VALUES (:studentId, :teacherId, :schoolId, :testId, :questionId, :answer, :correct, clock_timestamp())
            ON CONFLICT (student_id, test_id, question_id) DO UPDATE SET
                teacher_id = EXCLUDED.teacher_id,
                school_id = EXCLUDED.school_id,
                answer = EXCLUDED.answer,
                correct = EXCLUDED.correct,
                recorded_at = EXCLUDED.recorded_at
            """)
    int upsert(@Param("studentId") String studentId, @Param("teacherId") String teacherId,
               @Param("schoolId") String schoolId, @Param("testId") String testId,
               @Param("questionId") String questionId, @Param("answer") String answer,
               @Param("correct") boolean correct);
}
