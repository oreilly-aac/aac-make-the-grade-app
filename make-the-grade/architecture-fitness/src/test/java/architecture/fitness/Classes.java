package architecture.fitness;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Set;
import java.util.stream.Collectors;

/** The production classes of the eight services, imported once. */
final class Classes {

    static final JavaClasses PRODUCTION = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("mtg");

    private Classes() {
    }

    static boolean inPackageTree(JavaClass javaClass, String packageName) {
        return javaClass.getPackageName().equals(packageName) || javaClass.getPackageName().startsWith(packageName + ".");
    }

    static Set<JavaClass> of(Adl.Service service) {
        return PRODUCTION.stream().filter(c -> inPackageTree(c, service.rootPackage())).collect(Collectors.toSet());
    }

    /** Fully qualified names of classes in the given package tree that classes in from depend on. */
    static Set<String> dependenciesFrom(String fromPackage, String toPackage) {
        return PRODUCTION.stream().filter(c -> inPackageTree(c, fromPackage))
                .flatMap(c -> c.getDirectDependenciesFromSelf().stream())
                .map(d -> d.getTargetClass().getName())
                .filter(name -> name.startsWith(toPackage + "."))
                .collect(Collectors.toSet());
    }
}
