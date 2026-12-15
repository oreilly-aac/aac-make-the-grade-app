package mtg.testing.studentsignin.auth;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/**
 * The roster, HARDCODED for this exercise and deterministic so the seed data and the simulator can
 * reproduce it: s-001..s-100, 25 per school in school-1..school-4, teacher t-N teaches school-N,
 * everyone in school year 5.
 */
@Component
public class Roster {

    public record Student(String studentId, String schoolId, String teacherId, int gradeLevel) {
    }

    static final int STUDENTS = 100;
    static final int PER_SCHOOL = 25;
    static final int SCHOOL_YEAR = 5;

    private final Map<String, Student> students = IntStream.rangeClosed(1, STUDENTS)
            .mapToObj(Roster::student)
            .collect(Collectors.toUnmodifiableMap(Student::studentId, Function.identity()));

    private static Student student(int n) {
        int school = (n - 1) / PER_SCHOOL + 1;
        return new Student("s-%03d".formatted(n), "school-" + school, "t-" + school, SCHOOL_YEAR);
    }

    /** The student, only if the school and teacher given match the roster. */
    public Optional<Student> find(String studentId, String schoolId, String teacherId) {
        return Optional.ofNullable(studentId).map(students::get)
                .filter(s -> s.schoolId().equals(schoolId) && s.teacherId().equals(teacherId));
    }

    public int size() {
        return students.size();
    }
}
