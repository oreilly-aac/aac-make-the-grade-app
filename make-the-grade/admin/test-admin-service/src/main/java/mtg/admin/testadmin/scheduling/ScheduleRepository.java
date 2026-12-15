package mtg.admin.testadmin.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository extends JpaRepository<ScheduleEntry, String> {

    List<ScheduleEntry> findAllByOrderByScheduledDateAscTestIdAsc();
}
