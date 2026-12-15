package mtg.admin.testadmin.maintenance;

import java.util.Optional;

/** The port Test Scheduling depends on: look up one student test. */
public interface TestCatalog {

    Optional<TestView> findTest(String testId);
}
