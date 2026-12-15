package mtg.admin.testadmin.scheduling;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mtg.admin.testadmin.maintenance.TestCatalog;
import mtg.admin.testadmin.maintenance.TestView;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The schedule, and the one action the whole exercise turns on: starting the test day publishes the
 * selected scheduled test to the Administration Broker.
 */
@RestController
public class ScheduleController {

    public record ScheduleRequest(@JsonProperty("test_id") String testId,
                                  @JsonProperty("scheduled_date") LocalDate scheduledDate) {
    }

    private final ScheduleRepository schedule;
    private final TestCatalog catalog;
    private final ScheduledTestPublisher publisher;
    private final Clock clock;

    public ScheduleController(ScheduleRepository schedule, TestCatalog catalog,
                              ScheduledTestPublisher publisher, Clock clock) {
        this.schedule = schedule;
        this.catalog = catalog;
        this.publisher = publisher;
        this.clock = clock;
    }

    @GetMapping("/schedule")
    public List<Map<String, Object>> list() {
        LocalDate today = LocalDate.now(clock);
        return schedule.findAllByOrderByScheduledDateAscTestIdAsc().stream()
                .map(entry -> describe(entry, today)).toList();
    }

    @PostMapping("/schedule")
    @Transactional
    public Map<String, Object> scheduleTest(@RequestBody ScheduleRequest request) {
        TestView test = requireTest(request.testId());
        LocalDate date = request.scheduledDate() == null ? LocalDate.now(clock) : request.scheduledDate();
        ScheduleEntry entry = schedule.findById(test.getTestId())
                .orElseGet(() -> new ScheduleEntry(test.getTestId(), test.getGradeLevel(), date));
        entry.reschedule(date);
        return describe(schedule.save(entry), LocalDate.now(clock));
    }

    @PostMapping("/schedule/{testId}/start")
    @Transactional
    public Map<String, Object> startTestDay(@PathVariable String testId) {
        ScheduleEntry entry = schedule.findById(testId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "student test " + testId + " is not on the schedule"));
        ScheduledTestMessage message = publisher.toMessage(requireTest(testId));
        publisher.publish(message);
        entry.markStarted(clock.instant());
        Map<String, Object> out = describe(schedule.save(entry), LocalDate.now(clock));
        out.put("questions", message.questions().size());
        return out;
    }

    private TestView requireTest(String testId) {
        return catalog.findTest(testId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "no student test " + testId));
    }

    private Map<String, Object> describe(ScheduleEntry entry, LocalDate today) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("test_id", entry.getTestId());
        out.put("title", catalog.findTest(entry.getTestId()).map(TestView::getTitle).orElse(entry.getTestId()));
        out.put("grade_level", entry.getGradeLevel());
        out.put("scheduled_date", entry.getScheduledDate().toString());
        out.put("today", entry.getScheduledDate().equals(today));
        out.put("started_at", entry.getStartedAt() == null ? null : entry.getStartedAt().toString());
        return out;
    }
}
