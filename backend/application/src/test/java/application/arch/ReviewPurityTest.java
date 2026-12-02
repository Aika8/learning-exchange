package application.arch;

import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * LE-402: the session review ({@code application.review..}) is a pure function of the journal's events. It reads no
 * clock, does no I/O and knows no framework, so the same session always gets the same review. If the package is
 * empty or missing, the rules still pass ({@code allowEmptyShould}).
 */
@AnalyzeClasses(packages = "application.review", importOptions = ImportOption.DoNotIncludeTests.class)
class ReviewPurityTest {

    @ArchTest
    static final ArchRule reviewReadsNoClock = noClasses().that().resideInAPackage("application.review..")
            .should().dependOnClassesThat().areAssignableTo(Clock.class)
            .orShould().callMethodWhere(target(owner(assignableTo(Instant.class))).and(target(name("now"))))
            .orShould().callMethodWhere(target(owner(assignableTo(LocalDate.class))).and(target(name("now"))))
            .orShould().callMethodWhere(target(owner(assignableTo(LocalDateTime.class))).and(target(name("now"))))
            .orShould().callMethod(System.class, "currentTimeMillis")
            .orShould().callMethod(System.class, "nanoTime")
            .allowEmptyShould(true)
            .because("a review is computed from the session's events; time comes in as event data");

    @ArchTest
    static final ArchRule reviewDoesNoIoAndKnowsNoFramework = noClasses().that().resideInAPackage("application.review..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "java.io..", "java.nio.file..", "java.net..", "org.springframework..")
            .allowEmptyShould(true)
            .because("adapters do I/O; the review only computes");
}
