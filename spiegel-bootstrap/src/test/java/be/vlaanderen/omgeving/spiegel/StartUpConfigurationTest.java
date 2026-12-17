package be.vlaanderen.omgeving.spiegel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * Story 5 of feature 001, as far as it shows when SPieGeL starts: the whole application is started
 * with a configuration file, and a refusal is read from what the operator sees in the log.
 */
@ExtendWith(OutputCaptureExtension.class)
class StartUpConfigurationTest {

  private static final String STORE =
      """
      spiegel:
        data-sources:
          store:
            kind: sparql
            url: http://localhost:1/sparql
      """;

  @TempDir Path directory;

  @Test
  @DisplayName("A domain with only a base and a data source starts with the default endpoints")
  void startsWithDefaults() throws IOException {
    start(
        STORE
            + """
              tenants:
                example:
                  base: https://data.example.org
                  default-data-source: store
            """);
  }

  @Test
  @DisplayName("Without a configured tenant, SPieGeL does not start (ADR 0031)")
  void refusesToStartWithoutTenant(CapturedOutput output) {
    assertRefused(STORE, output, "no tenant is configured");
  }

  @Test
  @DisplayName("Without any configuration, SPieGeL does not start (ADR 0031)")
  void refusesToStartWithoutConfiguration(CapturedOutput output) {
    assertRefused("", output, "no tenant is configured");
  }

  @Test
  @DisplayName("AC-5.4 every violation of the validation rules is named at once")
  void namesEveryViolation(CapturedOutput output) {
    assertRefused(
        STORE
            + """
              tenants:
                example:
                  default-data-source: store
                  endpoints:
                    without-path:
                      kind: document
                      resource: "{base}/id/{id}"
                    bad-pattern:
                      kind: document
                      path: "/doc/{id:[0-9}"
                      resource: "{base}/id/{id}"
                    unknown-variable:
                      kind: redirect
                      path: /id/{id}
                      location: /doc/{other}
            """,
        output,
        "tenants[example].base",
        "endpoints[without-path].path",
        "is required",
        "endpoint 'bad-pattern' of tenant 'example'",
        "endpoint 'unknown-variable' of tenant 'example'",
        "'other'");
  }

  @Test
  @DisplayName("AC-5.4 a property that does not exist, such as a typing error, is refused")
  void refusesUnknownProperty(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(
            """
            description:
              kind: document
              path: /doc/{id}
              resource: "{base}/id/{id}"
              default-profle: full
            """),
        output,
        "default-profle");
  }

  @Test
  @DisplayName("AC-5.6 two endpoints that match the same path with equal precedence are refused")
  void refusesOverlappingEndpoints(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(
            """
            left:
              kind: document
              path: /x/{a}/c
              resource: "{base}/id/{a}"
            right:
              kind: document
              path: /x/b/{z}
              resource: "{base}/id/{z}"
            """),
        output,
        "'left'",
        "'right'",
        "equal precedence");
  }

  @Test
  @DisplayName("AC-5.7 an endpoint that names a data source that is not configured is refused")
  void refusesUnknownDataSource(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(
            """
            description:
              kind: document
              path: /doc/{id}
              resource: "{base}/id/{id}"
              data-source: elsewhere
            """),
        output,
        "endpoint 'description' of tenant 'example'",
        "'elsewhere'");
  }

  @Test
  @DisplayName("AC-5.10 an endpoint of a kind that is not built yet is refused")
  void refusesUnsupportedKind(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(
            """
            query:
              kind: sparql
              path: /sparql
            """),
        output,
        "endpoint 'query' of tenant 'example'",
        "'sparql'");
  }

  @Test
  @DisplayName("AC-5.11 several profiles without a default profile are refused")
  void refusesSeveralProfilesWithoutDefault(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(documentWithTwoProfiles("")),
        output,
        "endpoint 'description' of tenant 'example'",
        "default-profile");
  }

  @Test
  @DisplayName("AC-5.11 a default profile that the endpoint does not have is refused")
  void refusesUnknownDefaultProfile(CapturedOutput output) {
    assertRefused(
        tenantWithEndpoints(documentWithTwoProfiles("default-profile: other")),
        output,
        "endpoint 'description' of tenant 'example'",
        "'other'");
  }

  @Test
  @DisplayName("AC-5.9 with several domains, one without 'match' is refused")
  void refusesSecondTenantWithoutMatch(CapturedOutput output) {
    assertRefused(
        STORE
            + """
              tenants:
                first:
                  base: https://first.example.org
                  match:
                    host: first.example.org
                  default-data-source: store
                second:
                  base: https://second.example.org
                  default-data-source: store
            """,
        output,
        "tenant 'second'",
        "match");
  }

  private static String documentWithTwoProfiles(String defaultProfile) {
    return """
    description:
      kind: document
      path: /doc/{id}
      resource: "{base}/id/{id}"
      %s
      profiles:
        full:
          queries: ["CONSTRUCT WHERE { ?resource ?p ?o }"]
        summary:
          queries: ["CONSTRUCT WHERE { ?resource a ?type }"]
    """
        .formatted(defaultProfile);
  }

  private static String tenantWithEndpoints(String endpoints) {
    return STORE
        + """
          tenants:
            example:
              base: https://data.example.org
              default-data-source: store
              endpoints:
        """
        + endpoints.indent(8);
  }

  private void assertRefused(String yaml, CapturedOutput output, String... names) {
    assertThatThrownBy(() -> start(yaml)).isInstanceOf(Exception.class);
    assertThat(output).contains("APPLICATION FAILED TO START").contains(names);
  }

  /** Starts SPieGeL with the given configuration, and stops it again. */
  private void start(String yaml) throws IOException {
    Path file = Files.writeString(directory.resolve("spiegel.yml"), yaml);
    new SpringApplicationBuilder(SpiegelApplication.class)
        .run("--server.port=0", "--spring.config.additional-location=" + file.toUri())
        .close();
  }
}
