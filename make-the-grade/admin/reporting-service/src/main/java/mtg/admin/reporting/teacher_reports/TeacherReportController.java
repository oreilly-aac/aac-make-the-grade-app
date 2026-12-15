package mtg.admin.reporting.teacher_reports;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Teacher Reports: how each teacher's students did on each student test. */
@RestController
public class TeacherReportController {

    private static final String SQL = """
            SELECT teacher_id, school_id, test_id, COUNT(DISTINCT student_id) AS students, COUNT(*) AS answers, SUM(CASE WHEN correct THEN 1 ELSE 0 END) AS correct, ROUND(100.0 * AVG(CASE WHEN correct THEN 1 ELSE 0 END), 1) AS percent_correct
            FROM graded_answers
            WHERE (CAST(:testId AS VARCHAR) IS NULL OR test_id = :testId) AND recorded_at >= :since
            GROUP BY teacher_id, school_id, test_id ORDER BY teacher_id, test_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public TeacherReportController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/reports/teacher")
    public Map<String, Object> report(@RequestParam(name = "test_id", required = false) String testId,
                                      @RequestParam(name = "since", required = false) Instant since) {
        Instant from = since == null ? Instant.EPOCH : since;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("testId", testId)
                .addValue("since", Timestamp.from(from));
        List<Map<String, Object>> rows = jdbc.queryForList(SQL, params);
        long answers = rows.stream().mapToLong(row -> ((Number) row.get("answers")).longValue()).sum();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("report", "teacher");
        out.put("test_id", testId);
        out.put("since", from.toString());
        out.put("answers", answers);
        out.put("rows", rows);
        return out;
    }
}
