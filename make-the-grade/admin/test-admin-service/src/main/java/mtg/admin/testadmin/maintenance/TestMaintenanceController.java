package mtg.admin.testadmin.maintenance;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class TestMaintenanceController implements TestMaintenanceApi {

    private final TestListing listing;
    private final JsonMapper json = JsonMapper.builder().build();

    public TestMaintenanceController(TestListing listing) {
        this.listing = listing;
    }

    @Override
    public List<Map<String, Object>> tests() {
        return listing.listTests().stream().map(this::describe).toList();
    }

    private Map<String, Object> describe(TestView test) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("test_id", test.getTestId());
        out.put("title", test.getTitle());
        out.put("grade_level", test.getGradeLevel());
        out.put("questions", json.readTree(test.getQuestionsJson()));
        return out;
    }
}
