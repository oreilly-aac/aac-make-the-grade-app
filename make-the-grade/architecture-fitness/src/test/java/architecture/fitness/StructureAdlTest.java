package architecture.fitness;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Configuration;

/** mtg-structure.adl: DESCRIPTION Describe the Make the Grade domain services and their components. */
@DisplayName("ADL Structural (domain services and components)")
class StructureAdlTest {

    @Test
    @DisplayName("ASSERT(CLASSES are only CONTAINED within COMPONENTS within SERVICES)")
    void classesOnlyInComponents() {
        classes().should(liveInAComponentOrTheAppPackage()).check(Classes.PRODUCTION);
        classes().that(inAnAppPackage()).and().areTopLevelClasses().should().beMetaAnnotatedWith(Configuration.class)
                .because("an app package holds only the Spring Boot application class and configuration")
                .check(Classes.PRODUCTION);
    }

    @Test
    @DisplayName("ASSERT(each SERVICE HAS NO DEPENDENCY ON other services)")
    void servicesShareNoClasses() {
        for (Adl.Service service : Adl.SERVICES) {
            String[] others = Adl.SERVICES.stream().filter(s -> s != service)
                    .map(s -> s.rootPackage() + "..").toArray(String[]::new);
            noClasses().that().resideInAPackage(service.rootPackage() + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(others)
                    .because(service.as() + " shares no classes with another service, only messages")
                    .check(Classes.PRODUCTION);
        }
    }

    @Test
    @DisplayName("ASSERT(Test Scheduling IS DEPENDENT ON Test Maintenance)")
    void schedulingDependsOnMaintenance() {
        assertDependent("Test Administration", "Test Scheduling", "Test Maintenance");
    }

    @Test
    @DisplayName("ASSERT(Test Maintenance HAS NO DEPENDENCY ON other components)")
    void maintenanceIndependent() {
        assertIndependent("Test Administration", "Test Maintenance");
    }

    @Test
    @DisplayName("ASSERT(Student Reports, Teacher Reports, School Reports and Question Reports HAVE NO DEPENDENCY ON each other)")
    void reportsIndependent() {
        Stream.of("Student Reports", "Teacher Reports", "School Reports", "Question Reports")
                .forEach(report -> assertIndependent("Reporting", report));
    }

    @Test
    @DisplayName("ASSERT(Answer Submission IS DEPENDENT ON Question Delivery)")
    void answerSubmissionDependsOnQuestionDelivery() {
        assertDependent("Test Taker", "Answer Submission", "Question Delivery");
    }

    @Test
    @DisplayName("ASSERT(Question Delivery HAS NO DEPENDENCY ON other components)")
    void questionDeliveryIndependent() {
        assertIndependent("Test Taker", "Question Delivery");
    }

    @Test
    @DisplayName("ASSERT(Answer Capture IS DEPENDENT ON Auto Grade)")
    void answerCaptureDependsOnAutoGrade() {
        assertDependent("Auto Grader", "Answer Capture", "Auto Grade");
    }

    @Test
    @DisplayName("ASSERT(Auto Grade HAS NO DEPENDENCY ON other components)")
    void autoGradeIndependent() {
        assertIndependent("Auto Grader", "Auto Grade");
    }

    private static void assertDependent(String serviceName, String from, String to) {
        Adl.Service service = Adl.service(serviceName);
        assertThat(Classes.dependenciesFrom(service.component(from).packageName(), service.component(to).packageName()))
                .as("%s depends on at least one class of %s", from, to)
                .isNotEmpty();
    }

    private static void assertIndependent(String serviceName, String componentName) {
        Adl.Service service = Adl.service(serviceName);
        Adl.Component component = service.component(componentName);
        List<String> others = Stream.concat(
                service.components().stream().filter(c -> c != component).map(Adl.Component::packageName),
                Stream.of(service.appPackage())).toList();
        for (String other : others) {
            assertThat(Classes.dependenciesFrom(component.packageName(), other))
                    .as("%s must not depend on %s", componentName, other)
                    .isEmpty();
        }
    }

    private static com.tngtech.archunit.base.DescribedPredicate<JavaClass> inAnAppPackage() {
        return com.tngtech.archunit.base.DescribedPredicate.describe("are in a service's app package",
                c -> Adl.SERVICES.stream().anyMatch(s -> Classes.inPackageTree(c, s.appPackage())));
    }

    private static ArchCondition<JavaClass> liveInAComponentOrTheAppPackage() {
        return new ArchCondition<>("live in a component package of their service, or its app package") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                boolean contained = Adl.owningService(javaClass.getName())
                        .map(s -> Classes.inPackageTree(javaClass, s.appPackage())
                                || s.components().stream().anyMatch(c -> Classes.inPackageTree(javaClass, c.packageName())))
                        .orElse(false);
                events.add(new SimpleConditionEvent(javaClass, contained,
                        javaClass.getName() + (contained ? " is" : " is not") + " within a component of a service"));
            }
        };
    }
}
