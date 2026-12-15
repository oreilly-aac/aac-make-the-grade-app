package architecture.fitness;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The ADL's structural and static-coupling declarations, as data the build tests read. Mirrors the
 * DEFINE lines of the domain-services, data and static-quantum ADL files.
 */
final class Adl {

    static final String ADMINISTRATION_QUANTUM = "administration";
    static final String TESTING_QUANTUM = "testing";

    record Component(String name, String as, String packageName) {
    }

    record Service(String name, String as, String domain, String quantum, String rootPackage, String chartKey,
                   List<Component> components) {

        String moduleDir() {
            return domain + "/" + as;
        }

        String appPackage() {
            return rootPackage + ".app";
        }

        Component component(String componentName) {
            return components.stream().filter(c -> c.name().equals(componentName)).findFirst().orElseThrow();
        }
    }

    static final List<Service> SERVICES = List.of(
            service("Admin Sign-in", "admin-signin-service", "admin", ADMINISTRATION_QUANTUM, "adminSignin",
                    Map.of("Admin Authentication", "auth")),
            service("Test Administration", "test-admin-service", "admin", ADMINISTRATION_QUANTUM, "testAdmin",
                    Map.of("Test Maintenance", "maintenance", "Test Scheduling", "scheduling")),
            service("Reporting", "reporting-service", "admin", ADMINISTRATION_QUANTUM, "reporting",
                    Map.of("Student Reports", "student_reports", "Teacher Reports", "teacher_reports",
                            "School Reports", "school_reports", "Question Reports", "question_reports")),
            service("Student Sign-in", "student-signin-service", "testing", TESTING_QUANTUM, "studentSignin",
                    Map.of("Roster Authentication", "auth")),
            service("Test Publisher", "test-publisher-service", "testing", TESTING_QUANTUM, "testPublisher",
                    Map.of("Cache Loader", "loader")),
            service("Test Taker", "test-taker-service", "testing", TESTING_QUANTUM, "testTaker",
                    Map.of("Question Delivery", "questions", "Answer Submission", "answers")),
            service("Auto Grader", "auto-grader-service", "testing", TESTING_QUANTUM, "autoGrader",
                    Map.of("Answer Capture", "capture", "Auto Grade", "grade")),
            // Testing domain, but WITHIN the Administration Quantum with the database it writes.
            service("Answer Recorder", "answer-recorder-service", "testing", ADMINISTRATION_QUANTUM, "answerRecorder",
                    Map.of("Answer Writer", "writer")));

    /** DATABASE, CACHE and BROKER ... WITHIN their quantum. */
    static final Map<String, String> RESOURCE_QUANTUM = Map.of(
            "test-db", ADMINISTRATION_QUANTUM,
            "answers-db", ADMINISTRATION_QUANTUM,
            "qa-cache", TESTING_QUANTUM,
            "admin-broker", ADMINISTRATION_QUANTUM,
            "testing-broker", TESTING_QUANTUM);

    private Adl() {
    }

    private static Service service(String name, String as, String domain, String quantum, String chartKey,
                                   Map<String, String> components) {
        String root = "mtg." + domain + "." + as.replace("-service", "").replace("-", "");
        List<Component> list = components.entrySet().stream()
                .map(e -> new Component(e.getKey(), e.getValue(), root + "." + e.getValue()))
                .sorted(java.util.Comparator.comparing(Component::as))
                .toList();
        return new Service(name, as, domain, quantum, root, chartKey, list);
    }

    static Service service(String name) {
        return SERVICES.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }

    static Optional<Service> owningService(String className) {
        return SERVICES.stream().filter(s -> className.startsWith(s.rootPackage() + ".")).findFirst();
    }
}
