package mtg.admin.reporting.question_reports;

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

/** Question Reports: the correct rate of every question. */
@RestController
public class QuestionReportController {

    private static final String SQL = """
            SELECT test_id, question_id, COUNT(*) AS answers, SUM(CASE WHEN correct THEN 1 ELSE 0 END) AS correct, ROUND(1.0 * AVG(CASE WHEN correct THEN 1 ELSE 0 END), 3) AS correct_rate
            FROM graded_answers
            WHERE (CAST(:testId AS VARCHAR) IS NULL OR test_id = :testId) AND recorded_at >= :since
            GROUP BY test_id, question_id ORDER BY test_id, question_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public QuestionReportController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/reports/question")
    public Map<String, Object> report(@RequestParam(name = "test_id", required = false) String testId,
                                      @RequestParam(name = "since", required = false) Instant since) {
        Instant from = since == null ? Instant.EPOCH : since;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("testId", testId)
                .addValue("since", Timestamp.from(from));
        List<Map<String, Object>> rows = jdbc.queryForList(SQL, params);
        long answers = rows.stream().mapToLong(row -> ((Number) row.get("answers")).longValue()).sum();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("report", "question");
        out.put("test_id", testId);
        out.put("since", from.toString());
        out.put("answers", answers);
        out.put("rows", rows);
        return out;
    }
}
