package mtg.testing.studentsignin.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** POST /sign-in with {student_id, school_id, teacher_id}. */
@RestController
public class StudentSignInController {

    public record Credentials(@JsonProperty("student_id") String studentId,
                              @JsonProperty("school_id") String schoolId,
                              @JsonProperty("teacher_id") String teacherId) {
    }

    private final Roster roster;
    private final StudentTokens tokens;

    public StudentSignInController(Roster roster, StudentTokens tokens) {
        this.roster = roster;
        this.tokens = tokens;
    }

    @PostMapping("/sign-in")
    public ResponseEntity<Map<String, Object>> signIn(@RequestBody Credentials credentials) {
        return roster.find(credentials.studentId(), credentials.schoolId(), credentials.teacherId())
                .map(student -> ResponseEntity.ok(Map.<String, Object>of(
                        "token", tokens.issue(student),
                        "student_id", student.studentId(),
                        "school_id", student.schoolId(),
                        "teacher_id", student.teacherId(),
                        "grade_level", student.gradeLevel())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                        "error", "student id, school id and teacher id do not match the roster")));
    }
}
