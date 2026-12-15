package architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaMethodCall;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * mtg-data.adl: DESCRIPTION Define service, database and cache relationships. Checked by configuration
 * (the chart's per-service database, cache and broker, which become DB_URL, CACHE_URL and BROKER_URL)
 * and by the code's calls into the cache client.
 */
@DisplayName("ADL Data (database and cache ownership)")
class DataAdlTest {

    private static final Set<String> CACHE_WRITES_OF_QUESTIONS = Set.of(
            "HashOperations.put", "HashOperations.putAll", "ListOperations.rightPush", "ListOperations.leftPush",
            "ListOperations.rightPushAll", "ListOperations.set");
    private static final Set<String> CACHE_WRITES_OF_POSITIONS = Set.of(
            "ValueOperations.increment", "StringRedisTemplate.execute(RedisScript)", "RedisTemplate.execute(RedisScript)");
    private static final Set<String> CACHE_READS = Set.of(
            "ValueOperations.get", "HashOperations.get", "HashOperations.entries", "ListOperations.index",
            "ListOperations.range", "ListOperations.size", "HashOperations.multiGet");

    @Test
    @DisplayName("ASSERT(Test Database is only accessed by Test Administration and Admin Sign-in)")
    void testDatabaseOwners() {
        assertThat(servicesUsing("database", "test-db")).containsExactlyInAnyOrder("Test Administration", "Admin Sign-in");
        assertThat(servicesWithDatasourceFor("/test}")).containsExactlyInAnyOrder("Test Administration", "Admin Sign-in");
    }

    @Test
    @DisplayName("ASSERT(Student Answers Database is only accessed by Answer Recorder and Reporting)")
    void answersDatabaseOwners() {
        assertThat(servicesUsing("database", "answers-db")).containsExactlyInAnyOrder("Answer Recorder", "Reporting");
        assertThat(servicesWithDatasourceFor("/answers}")).containsExactlyInAnyOrder("Answer Recorder", "Reporting");
    }

    @Test
    @DisplayName("ASSERT(Question and answer key entries in the Question Answer Cache are only written by Test Publisher)")
    void questionEntriesWrittenOnlyByTestPublisher() {
        assertThat(servicesCalling(CACHE_WRITES_OF_QUESTIONS)).containsExactly("Test Publisher");
    }

    @Test
    @DisplayName("ASSERT(Student position entries in the Question Answer Cache are only written by Test Taker)")
    void positionsWrittenOnlyByTestTaker() throws IOException {
        assertThat(servicesCalling(CACHE_WRITES_OF_POSITIONS)).containsExactly("Test Taker");
        assertThat(servicesWhoseSourceMentions(":position")).containsExactly("Test Taker");
    }

    @Test
    @DisplayName("ASSERT(Question Answer Cache is only read by Test Taker and Auto Grader)")
    void cacheReadOnlyByTakerAndGrader() {
        assertThat(servicesCalling(CACHE_READS)).containsExactlyInAnyOrder("Test Taker", "Auto Grader");
        assertThat(servicesUsing("cache", "qa-cache"))
                .containsExactlyInAnyOrder("Test Publisher", "Test Taker", "Auto Grader");
    }

    @Test
    @DisplayName("ASSERT(Student Sign-in accesses no database)")
    void studentSigninHasNoDatabase() {
        Adl.Service signin = Adl.service("Student Sign-in");
        assertThat(Repo.chartValue(signin, "database")).isEmpty();
        assertThat(Repo.chartValue(signin, "cache")).isEmpty();
        assertThat(Repo.applicationYaml(signin).path("spring").has("datasource")).isFalse();
        assertThat(Classes.of(signin)).allSatisfy(c -> assertThat(c.getDirectDependenciesFromSelf())
                .noneMatch(d -> Stream.of("jakarta.persistence", "org.springframework.jdbc", "java.sql",
                        "org.springframework.data").anyMatch(d.getTargetClass().getPackageName()::startsWith)));
    }

    static Set<String> servicesUsing(String key, String value) {
        return Adl.SERVICES.stream().filter(s -> value.equals(Repo.chartValue(s, key)))
                .map(Adl.Service::name).collect(Collectors.toSet());
    }

    private static Set<String> servicesWithDatasourceFor(String databaseSuffix) {
        return Adl.SERVICES.stream()
                .filter(s -> Repo.applicationYaml(s).path("spring").path("datasource").path("url").asString("")
                        .endsWith(databaseSuffix))
                .map(Adl.Service::name).collect(Collectors.toSet());
    }

    private static Set<String> servicesCalling(Set<String> ownerDotMethods) {
        return Adl.SERVICES.stream()
                .filter(s -> Classes.of(s).stream().flatMap(c -> c.getMethodCallsFromSelf().stream())
                        .anyMatch(call -> ownerDotMethods.contains(simple(call))))
                .map(Adl.Service::name).collect(Collectors.toSet());
    }

    private static String simple(JavaMethodCall call) {
        String name = call.getTargetOwner().getSimpleName() + "." + call.getName();
        List<com.tngtech.archunit.core.domain.JavaClass> params = call.getTarget().getRawParameterTypes();
        return "execute".equals(call.getName()) && !params.isEmpty()
                ? name + "(" + params.get(0).getSimpleName() + ")" : name;
    }

    private static Set<String> servicesWhoseSourceMentions(String text) throws IOException {
        Set<String> found = new java.util.HashSet<>();
        for (Adl.Service service : Adl.SERVICES) {
            Path root = Repo.path(service.moduleDir() + "/src/main/java");
            try (Stream<Path> files = Files.walk(root)) {
                List<Path> java = files.filter(p -> p.toString().endsWith(".java")).toList();
                for (Path file : java) {
                    if (Files.readString(file).contains(text)) {
                        found.add(service.name());
                    }
                }
            }
        }
        return found;
    }
}
