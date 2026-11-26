package com.novabank.wallet;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import jakarta.persistence.Entity;

/** Keeps the package boundaries that the architecture document relies on. */
@AnalyzeClasses(packages = "com.novabank.wallet", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domain_does_not_depend_on_delivery_or_persistence_adapters =
            noClasses().that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..web..", "..service..", "..repository..", "..client..");

    @ArchTest
    static final ArchRule controllers_live_in_web =
            classes().that().haveSimpleNameEndingWith("Controller")
                    .should().resideInAPackage("..web..");

    @ArchTest
    static final ArchRule web_uses_services_not_repositories =
            noClasses().that().resideInAPackage("..web..")
                    .should().dependOnClassesThat().resideInAPackage("..repository..");

    @ArchTest
    static final ArchRule repositories_are_interfaces =
            classes().that().haveSimpleNameEndingWith("Repository")
                    .should().beInterfaces();

    @ArchTest
    static final ArchRule jpa_entities_stay_in_domain =
            classes().that().areAnnotatedWith(Entity.class)
                    .should().resideInAPackage("..domain..");
}
