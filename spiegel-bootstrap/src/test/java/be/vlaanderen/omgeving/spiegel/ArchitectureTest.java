package be.vlaanderen.omgeving.spiegel;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces the dependency rules of the hexagonal design (NFR-Q-01, see {@code
 * docs/analysis/05-architecture/module-structure.md}).
 */
@AnalyzeClasses(
    packages = "be.vlaanderen.omgeving.spiegel",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule modelIsFrameworkFree =
      noClasses()
          .that()
          .resideInAPackage("..spiegel.model..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework..",
              "jakarta.servlet..",
              "..spiegel.application..",
              "..spiegel.adapter..")
          .because("the domain model must not depend on frameworks, use cases or adapters");

  @ArchTest
  static final ArchRule applicationIsFrameworkFree =
      noClasses()
          .that()
          .resideInAPackage("..spiegel.application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("org.springframework..", "jakarta.servlet..", "..spiegel.adapter..")
          .because("use cases and ports (the hexagon) must not depend on frameworks or adapters");

  @ArchTest
  static final ArchRule coreKnowsOnlyGraphsOfJena =
      noClasses()
          .that()
          .resideInAnyPackage("..spiegel.model..", "..spiegel.application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.apache.jena.sparql..",
              "org.apache.jena.query..",
              "org.apache.jena.riot..",
              "org.apache.jena.http..",
              "org.apache.jena.rdflink..")
          .because("the core uses Jena's graphs only, and no SPARQL or RDF formats (ADR 0010)");

  // vervangen met inboundAndOutboundadaptersAreIndependent
  //    @ArchTest
  //    static final ArchRule adaptersAreIndependent = slices()
  //            .matching("be.vlaanderen.omgeving.spiegel.adapter.(*).(*)..")
  //            .should().notDependOnEachOther()
  //            .allowEmptyShould(true)
  //            .because("adapters depend on the application and model only, never on each other");

  @ArchTest
  static final ArchRule inboundAndOutboundadaptersAreIndependent =
      slices()
          .matching("be.vlaanderen.omgeving.spiegel.adapter.(*)..")
          .should()
          .notDependOnEachOther()
          .allowEmptyShould(true)
          .because(
              "inbound and outbound adapters must not depend on each other, "
                  + "but adapters on the same side (e.g. multiple adapter-out implementations) may");
}
