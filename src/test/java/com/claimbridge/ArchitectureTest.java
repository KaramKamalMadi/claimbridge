package com.claimbridge;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.claimbridge", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule canonicalModelDependsOnNoOtherPackage = noClasses()
            .that().resideInAPackage("com.claimbridge.claim..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.claimbridge.intake..", "com.claimbridge.duplicate..", "com.claimbridge.policycore..",
                    "com.claimbridge.outcome..", "com.claimbridge.support..");

    @ArchTest
    static final ArchRule nothingDependsOnAnIntakeChannel = noClasses()
            .that().resideOutsideOfPackage("com.claimbridge.intake..")
            .should().dependOnClassesThat().resideInAPackage("com.claimbridge.intake..");

    @ArchTest
    static final ArchRule intakeChannelsDoNotKnowEachOther = slices()
            .matching("com.claimbridge.intake.(*)..")
            .should().notDependOnEachOther();

    @ArchTest
    static final ArchRule onlyThePolicyCoreAdapterKnowsPolicyCore = noClasses()
            .that().resideOutsideOfPackage("com.claimbridge.policycore..")
            .should().dependOnClassesThat().resideInAPackage("com.claimbridge.policycore..");

    @ArchTest
    static final ArchRule packagesAreFreeOfCycles = slices()
            .matching("com.claimbridge.(*)..")
            .should().beFreeOfCycles();
}
