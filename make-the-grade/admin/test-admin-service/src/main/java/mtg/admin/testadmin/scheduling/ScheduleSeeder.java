package mtg.admin.testadmin.scheduling;

import java.time.Clock;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds the schedule on first start, idempotently: year5-math-a is scheduled for today in the
 * authority's time zone (global.timeZone), and year5-science-a stays unscheduled.
 */
@Component
public class ScheduleSeeder implements ApplicationRunner {

    static final String SEEDED_TEST = "year5-math-a";
    private static final Logger LOG = LoggerFactory.getLogger(ScheduleSeeder.class);

    private final ScheduleRepository schedule;
    private final Clock clock;

    public ScheduleSeeder(ScheduleRepository schedule, Clock clock) {
        this.schedule = schedule;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (schedule.existsById(SEEDED_TEST)) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        schedule.save(new ScheduleEntry(SEEDED_TEST, 5, today));
        LOG.info("Scheduled {} for {} ({})", SEEDED_TEST, today, clock.getZone());
    }
}
