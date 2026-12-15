package architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

/** mtg-static-quantum.adl: DESCRIPTION Define the quanta, what each contains, and the communication between them. */
@DisplayName("ADL Static Coupling (the quanta)")
class StaticCouplingAdlTest {

    static final Set<String> PUBLISHERS = Set.of("Test Administration", "Test Taker", "Auto Grader");
    static final Map<String, String> CROSS_QUANTUM_CONSUMERS = Map.of(
            "Test Publisher", "admin-broker",
            "Answer Recorder", "testing-broker");
    static final Map<String, String> GATEWAY_QUANTUM = Map.of(
            "admin-gateway", Adl.ADMINISTRATION_QUANTUM,
            "testing-gateway", Adl.TESTING_QUANTUM);

    @Test
    @DisplayName("ASSERT(Test Database is only accessed by Administration Quantum services)")
    void testDatabaseInAdministrationQuantum() {
        assertOnlyAdministrationQuantum("test-db");
    }

    @Test
    @DisplayName("ASSERT(Student Answers Database is only accessed by Administration Quantum services)")
    void answersDatabaseInAdministrationQuantum() {
        assertOnlyAdministrationQuantum("answers-db");
    }

    @Test
    @DisplayName("ASSERT(Do not allow static coupling between quanta not specified here)")
    void noUnspecifiedCouplingBetweenQuanta() throws IOException {
        for (Adl.Service service : Adl.SERVICES) {
            for (String key : List.of("database", "cache")) {
                String resource = Repo.chartValue(service, key);
                if (!resource.isEmpty()) {
                    assertThat(Adl.RESOURCE_QUANTUM.get(resource)).as("%s %s %s", service.as(), key, resource)
                            .isEqualTo(service.quantum());
                }
            }
            String broker = Repo.chartValue(service, "broker");
            if (!broker.isEmpty() && !Adl.RESOURCE_QUANTUM.get(broker).equals(service.quantum())) {
                assertThat(CROSS_QUANTUM_CONSUMERS).as("%s reads %s across the quanta", service.as(), broker)
                        .containsEntry(service.name(), broker);
            }
        }
        for (var gateway : GATEWAY_QUANTUM.entrySet()) {
            for (String target : proxiedServices(gateway.getKey())) {
                assertThat(Adl.SERVICES).as("%s forwards to %s", gateway.getKey(), target)
                        .anyMatch(s -> s.as().equals(target) && s.quantum().equals(gateway.getValue()));
            }
        }
    }

    @Test
    @DisplayName("ASSERT(No library is shared between Administration Quantum and Testing Quantum)")
    void noSharedLibrary() throws Exception {
        Set<String> expectedModules = Stream.concat(Adl.SERVICES.stream().map(Adl.Service::moduleDir),
                Stream.of("architecture-fitness")).collect(Collectors.toSet());
        assertThat(texts(pom(Repo.path("pom.xml")), "module")).containsExactlyInAnyOrderElementsOf(expectedModules);
        try (Stream<Path> poms = Files.walk(Repo.ROOT)) {
            assertThat(poms.filter(p -> p.getFileName().toString().equals("pom.xml"))
                    .filter(p -> Stream.of("target", "node_modules", ".git").noneMatch(p.toString()::contains))
                    .map(p -> Repo.ROOT.relativize(p.getParent()).toString())
                    .filter(dir -> !dir.isEmpty()))
                    .as("no Maven module besides the eight services and architecture-fitness")
                    .containsExactlyInAnyOrderElementsOf(expectedModules);
        }
        for (Adl.Service service : Adl.SERVICES) {
            assertThat(texts(pom(Repo.path(service.moduleDir() + "/pom.xml")), "groupId"))
                    .as("%s depends on no module of this repository", service.as())
                    .filteredOn("mtg"::equals).hasSize(1);
        }
    }

    @Test
    @DisplayName("ASSERT(Each quantum publishes only to its own broker: Test Administration publishes the scheduled test to the Administration Broker, Test Taker and Auto Grader publish the student answer and the graded answer to the Testing Broker)")
    void publishOnlyToOwnBroker() {
        assertThat(publishingServices()).containsExactlyInAnyOrderElementsOf(PUBLISHERS);
        assertThat(Repo.chartValue(Adl.service("Test Administration"), "broker")).isEqualTo("admin-broker");
        assertThat(Repo.chartValue(Adl.service("Test Taker"), "broker")).isEqualTo("testing-broker");
        assertThat(Repo.chartValue(Adl.service("Auto Grader"), "broker")).isEqualTo("testing-broker");
        for (String publisher : PUBLISHERS) {
            Adl.Service service = Adl.service(publisher);
            assertThat(Adl.RESOURCE_QUANTUM.get(Repo.chartValue(service, "broker"))).isEqualTo(service.quantum());
        }
    }

    @Test
    @DisplayName("ASSERT(The only communication between quanta is a consumer reading the other quantum's broker: Test Publisher reads the scheduled test from the Administration Broker and Answer Recorder reads the graded answer from the Testing Broker)")
    void onlyConsumersCrossTheQuanta() {
        Map<String, String> crossing = Adl.SERVICES.stream()
                .filter(s -> !Repo.chartValue(s, "broker").isEmpty())
                .filter(s -> !Adl.RESOURCE_QUANTUM.get(Repo.chartValue(s, "broker")).equals(s.quantum()))
                .collect(Collectors.toMap(Adl.Service::name, s -> Repo.chartValue(s, "broker")));
        assertThat(crossing).isEqualTo(CROSS_QUANTUM_CONSUMERS);
        assertThat(publishingServices()).doesNotContainAnyElementsOf(CROSS_QUANTUM_CONSUMERS.keySet());
    }

    static Set<String> publishingServices() {
        return Adl.SERVICES.stream()
                .filter(s -> Classes.of(s).stream().flatMap(c -> c.getMethodCallsFromSelf().stream())
                        .anyMatch(call -> call.getTargetOwner().getSimpleName().equals("RabbitTemplate")
                                && call.getName().startsWith("convertAndSend")))
                .map(Adl.Service::name).collect(Collectors.toSet());
    }

    static Set<String> proxiedServices(String gateway) throws IOException {
        Matcher m = Pattern.compile("proxy_pass\\s+http://([a-z0-9-]+)[:/;]")
                .matcher(Files.readString(Repo.path("gateways/" + gateway + "/nginx.conf")));
        Set<String> targets = new java.util.TreeSet<>();
        while (m.find()) {
            targets.add(m.group(1));
        }
        return targets;
    }

    private static void assertOnlyAdministrationQuantum(String database) {
        assertThat(Adl.SERVICES.stream().filter(s -> database.equals(Repo.chartValue(s, "database"))))
                .isNotEmpty()
                .allMatch(s -> s.quantum().equals(Adl.ADMINISTRATION_QUANTUM));
    }

    private static Document pom(Path file) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file.toFile());
    }

    private static List<String> texts(Document doc, String tag) {
        NodeList nodes = doc.getElementsByTagName(tag);
        return java.util.stream.IntStream.range(0, nodes.getLength())
                .mapToObj(i -> nodes.item(i).getTextContent().trim()).toList();
    }
}
