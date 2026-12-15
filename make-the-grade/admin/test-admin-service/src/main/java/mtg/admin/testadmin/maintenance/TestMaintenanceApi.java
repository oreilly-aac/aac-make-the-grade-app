package mtg.admin.testadmin.maintenance;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;

/** REST contract of Test Maintenance, as the Admin UI's Tests area reads it. */
public interface TestMaintenanceApi {

    @GetMapping("/tests")
    List<Map<String, Object>> tests();
}
