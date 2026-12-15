package mtg.admin.testadmin.scheduling;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** Which student test, for which school year, on which day of the authority's calendar. */
@Entity
@Table(name = "schedule")
public class ScheduleEntry {

    @Id
    @Column(name = "test_id")
    private String testId;

    @Column(name = "grade_level")
    private int gradeLevel;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "started_at")
    private Instant startedAt;

    protected ScheduleEntry() {
    }

    public ScheduleEntry(String testId, int gradeLevel, LocalDate scheduledDate) {
        this.testId = testId;
        this.gradeLevel = gradeLevel;
        this.scheduledDate = scheduledDate;
    }

    public String getTestId() {
        return testId;
    }

    public int getGradeLevel() {
        return gradeLevel;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void reschedule(LocalDate date) {
        this.scheduledDate = date;
    }

    public void markStarted(Instant when) {
        this.startedAt = when;
    }
}
