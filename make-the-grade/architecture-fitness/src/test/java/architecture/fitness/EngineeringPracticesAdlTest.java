package architecture.fitness;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaPackage;
import com.tngtech.archunit.library.metrics.ArchitectureMetrics;
import com.tngtech.archunit.library.metrics.ComponentDependencyMetrics;
import com.tngtech.archunit.library.metrics.MetricsComponents;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.cpd.CPDConfiguration;
import net.sourceforge.pmd.cpd.CpdAnalysis;
import net.sourceforge.pmd.cpd.Mark;
import net.sourceforge.pmd.cpd.Match;
import net.sourceforge.pmd.lang.rule.RulePriority;
import net.sourceforge.pmd.reporting.Report;
import net.sourceforge.pmd.reporting.RuleViolation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** mtg-engineering.adl: DESCRIPTION Code-level limits every Make the Grade service must respect. */
@DisplayName("ADL Engineering Practices (code-level limits)")
class EngineeringPracticesAdlTest {

    static final int MAX_CYCLOMATIC_COMPLEXITY = 10;
    static final double MAX_DISTANCE = 0.3;
    static final int MAX_DUP_LINES = 10;

    @Test
    @DisplayName("ASSERT(cyclomatic complexity of m < MAX_CYCLOMATIC_COMPLEXITY)")
    void cyclomaticComplexity() {
        PMDConfiguration config = new PMDConfiguration();
        config.setMinimumPriority(RulePriority.LOW);
        config.addRuleSet(Repo.path("config/pmd/cyclomatic-complexity.xml").toString());
        config.setIgnoreIncrementalAnalysis(true);
        Adl.SERVICES.forEach(s -> config.addInputPath(sources(s)));
        List<String> violations = new ArrayList<>();
        try (PmdAnalysis pmd = PmdAnalysis.create(config)) {
            Report report = pmd.performAnalysisAndCollectReport();
            for (RuleViolation v : report.getViolations()) {
                violations.add(v.getFileId().getFileName() + ":" + v.getBeginLine() + " " + v.getDescription());
            }
        }
        assertThat(violations).as("methods with cyclomatic complexity >= %d", MAX_CYCLOMATIC_COMPLEXITY).isEmpty();
    }

    @Test
    @DisplayName("ASSERT(normalized distance from the main sequence of c < MAX_DISTANCE)")
    void distanceFromTheMainSequence() {
        List<String> tooFar = new ArrayList<>();
        System.out.printf("%n%-24s %-18s %12s %12s %10s%n", "service", "component", "abstractness", "instability", "distance");
        for (Adl.Service service : Adl.SERVICES) {
            Set<JavaPackage> packages = service.components().stream()
                    .map(c -> Classes.PRODUCTION.getPackage(c.packageName()))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            ComponentDependencyMetrics metrics =
                    ArchitectureMetrics.componentDependencyMetrics(MetricsComponents.fromPackages(packages));
            for (Adl.Component component : service.components()) {
                String id = component.packageName();
                double distance = metrics.getNormalizedDistanceFromMainSequence(id);
                System.out.printf("%-24s %-18s %12.2f %12.2f %10.2f%n", service.as(), component.as(),
                        metrics.getAbstractness(id), metrics.getInstability(id), distance);
                if (distance >= MAX_DISTANCE) {
                    tooFar.add(service.as() + "/" + component.as() + " D=" + distance);
                }
            }
        }
        assertThat(tooFar).as("components at or beyond MAX_DISTANCE %s", MAX_DISTANCE).isEmpty();
    }

    @Test
    @DisplayName("ASSERT(no code file in s has more than MAX_DUP_LINES identical lines of code from any file in another service)")
    void noCodeDuplicatedAcrossServices() throws Exception {
        CPDConfiguration config = new CPDConfiguration();
        config.setMinimumTileSize(30);
        config.setOnlyRecognizeLanguage(config.getLanguageRegistry().getLanguageById("java"));
        config.setInputPathList(Adl.SERVICES.stream().map(EngineeringPracticesAdlTest::sources).toList());
        List<String> duplicates = new ArrayList<>();
        try (CpdAnalysis cpd = CpdAnalysis.create(config)) {
            cpd.performAnalysis(report -> report.getMatches().forEach(match -> collect(match, duplicates)));
        }
        assertThat(duplicates).as("runs of %d or more identical lines shared between services", MAX_DUP_LINES).isEmpty();
    }

    private static void collect(Match match, List<String> duplicates) {
        if (match.getLineCount() < MAX_DUP_LINES) {
            return;
        }
        Set<String> services = new LinkedHashSet<>();
        List<String> places = new ArrayList<>();
        for (Mark mark : match) {
            String file = mark.getLocation().getFileId().getAbsolutePath();
            services.add(serviceOf(file));
            places.add(file + ":" + mark.getLocation().getStartLine());
        }
        if (services.size() > 1) {
            duplicates.add(match.getLineCount() + " lines in " + places);
        }
    }

    private static String serviceOf(String file) {
        return Adl.SERVICES.stream().filter(s -> file.contains("/" + s.moduleDir() + "/"))
                .map(Adl.Service::as).findFirst().orElse(file);
    }

    private static Path sources(Adl.Service service) {
        return Repo.path(service.moduleDir() + "/src/main/java");
    }
}
