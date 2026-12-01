package com.miqu3iasg.banking.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

/**
 * Architectural validation for banking-mvp.
 *
 * <p>These rules encode the <i>current</i> architecture and are intentionally conservative: they
 * must pass on the existing codebase. The purpose is to establish the ArchUnit infrastructure and
 * reusable testing patterns, not to remediate existing architectural debt. New, stricter rules
 * should be added in a separate initiative once baselines are accepted.
 *
 * <p>Layer convention (API -&gt; Service -&gt; Domain -&gt; Infrastructure):
 *
 * <ul>
 *   <li>API: {@code ...api} (controllers)
 *   <li>Service: {@code ...service}
 *   <li>Domain: {@code ...domain}
 *   <li>Infrastructure: {@code ...repository}, {@code ...gateway}, {@code ...config}, {@code
 *       ...exception}, {@code ...scheduler}, {@code ...metrics}, {@code ...audit}, {@code
 *       ...listener}, {@code ...security}, {@code ...util}
 * </ul>
 */
class ArchitectureTest {

    /** The Base. */
    private static final String BASE = "com.miqu3iasg.banking";

    private static JavaClasses loadClasses() {
        return new ClassFileImporter().importPackages(BASE);
    }

    @Test
    void domainClassesDoNotDependOnApiControllers() {
        JavaClasses classes = loadClasses();
        noClasses()
                .that()
                .resideInAPackage(BASE + "..domain..")
                .should()
                .accessClassesThat()
                .areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
                .check(classes);
    }

    @Test
    void serviceLayerDoesNotDependOnApiControllers() {
        JavaClasses classes = loadClasses();
        noClasses()
                .that()
                .resideInAPackage(BASE + "..service..")
                .should()
                .accessClassesThat()
                .areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
                .check(classes);
    }
}
