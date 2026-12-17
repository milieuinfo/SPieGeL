package be.vlaanderen.omgeving.spiegel;

import static org.assertj.core.api.Assertions.assertThat;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantMatch;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration.DescriptionQueries;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ByteArrayResource;

/** Story 5 of feature 001: what the adapters get from a configuration in YAML. */
class ConfigurationMapperTest {

  private static final String STORES =
      """
      spiegel:
        data-sources:
          store:
            kind: sparql
            url: http://localhost:3030/example/sparql
          slow-store:
            kind: sparql
            url: http://localhost:3031/example/sparql
            timeout: 45s
      """;

  @Test
  @DisplayName("AC-5.5 the time-out per data source is 10 seconds, unless configured")
  void timeoutHasDefault() throws IOException {
    var dataSources = map(tenant("")).dataSources();

    assertThat(dataSources)
        .extracting("name", "timeout")
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple("store", Duration.ofSeconds(10)),
            org.assertj.core.groups.Tuple.tuple("slow-store", Duration.ofSeconds(45)));
  }

  @Test
  @DisplayName("AC-5.1 a domain without endpoints gets a redirect and a document with the defaults")
  void tenantWithoutEndpointsGetsDefaults() throws IOException {
    var result = map(tenant(""));

    TenantConfiguration tenant = result.rest().tenants().getFirst();
    assertThat(tenant.base()).hasToString("https://data.example.org");
    assertThat(tenant.match()).isEqualTo(TenantMatch.EVERYTHING);
    assertThat(tenant.endpoints())
        .satisfiesExactly(
            thing -> {
              assertThat(thing).isInstanceOf(EndpointConfiguration.Redirect.class);
              assertThat(thing.path()).hasToString("/id/{concept}/{id}");
            },
            description -> {
              assertThat(description).isInstanceOf(EndpointConfiguration.Document.class);
              assertThat(description.path()).hasToString("/doc/{concept}/{id}");
            });
    assertThat(queries(result, "store", "example.description").byProfile())
        .containsOnlyKeys("default")
        .containsEntry("default", DescriptionQueries.SHIPPED);
  }

  @Test
  @DisplayName("AC-5.8 an endpoint keeps the queries of each profile, and knows its default")
  void endpointHasProfiles() throws IOException {
    var result =
        map(
            tenant(
                """
                endpoints:
                  one:
                    kind: document
                    path: /one/{id}
                    resource: "{base}/id/{id}"
                    profiles:
                      only: { queries: [Q1] }
                  several:
                    kind: document
                    path: /several/{id}
                    resource: "{base}/id/{id}"
                    data-source: slow-store
                    default-profile: full
                    profiles:
                      summary: { queries: [Q2] }
                      full: { queries: [Q3, Q4] }
                """));

    assertThat(result.violations()).isEmpty();
    assertThat(result.rest().tenants().getFirst().endpoints())
        .extracting("defaultProfile")
        .containsExactly("only", "full");
    assertThat(queries(result, "store", "example.one").byProfile().get("only"))
        .containsExactly("Q1");
    assertThat(queries(result, "slow-store", "example.several").byProfile().get("full"))
        .containsExactly("Q3", "Q4");
  }

  @Test
  @DisplayName("AC-5.12 a domain replaces the shipped default queries")
  void tenantReplacesDefaultQueries() throws IOException {
    var result = map(tenant("profiles: { default: { queries: [Q1] } }"));

    assertThat(result.violations()).isEmpty();
    assertThat(queries(result, "store", "example.description").byProfile().get("default"))
        .containsExactly("Q1");
  }

  @Test
  @DisplayName("AC-5.6 a location that is neither a path nor a URL is refused")
  void refusesLocationThatIsNoUrl() throws IOException {
    for (String location : new String[] {"doc/{id}", "{id}", "{base}doc/{id}", "ftp://x/{id}"}) {
      var result =
          map(
              tenant(
                  """
                  endpoints:
                    thing:
                      kind: redirect
                      path: /id/{id}
                      location: "%s"
                  """
                      .formatted(location)));

      assertThat(result.violations()).singleElement().asString().contains("'thing'", location);
    }
  }

  @Test
  @DisplayName("ADR 0031, decision 11: a resource URI without a path is refused")
  void refusesResourceWithoutPath() throws IOException {
    for (String resource : new String[] {"{base}#{id}", "https://{id}", "urn:x:{id}", "/id/{id}"}) {
      var result =
          map(
              tenant(
                  """
                  endpoints:
                    thing:
                      kind: document
                      path: /doc/{id}
                      resource: "%s"
                  """
                      .formatted(resource)));

      assertThat(result.violations()).singleElement().asString().contains("'thing'", resource);
    }
  }

  @ParameterizedTest
  @CsvSource({
    "data.example.org:8443, /doc/{id}, '{base}/id/{id}', is not a host name",
    "https://data.example.org, /doc/{id}, '{base}/id/{id}', is not a host name",
    "data.example.org, /my docs/{id}, '{base}/id/{id}', location '/my docs/{id}' is not a URI",
    "data.example.org, /doc/{id}, '{base}/id/my things/{id}', is not a URI",
  })
  @DisplayName("AC-5.4 a host or a template that can never work is refused")
  void refusesWhatCannotWork(String host, String location, String resource, String violation)
      throws IOException {
    var result =
        map(
            """
            spiegel:
              data-sources: { store: { kind: sparql, url: "http://localhost:1/sparql" } }
              tenants:
                example:
                  base: https://data.example.org
                  match: { host: "%s" }
                  default-data-source: store
                  endpoints:
                    thing: { kind: redirect, path: "/id/{id}", location: "%s" }
                    description: { kind: document, path: "/doc/{id}", resource: "%s" }
            """
                .formatted(host, location, resource));

    assertThat(result.violations()).singleElement().asString().contains(violation);
  }

  @Test
  @DisplayName("ADR 0030, decision 6: the configuration for local development is valid")
  void acceptsLocalConfiguration() throws IOException {
    var result = map(Files.readString(Path.of("config/application-dev.yml")));

    assertThat(result.violations()).isEmpty();
    assertThat(result.rest().tenants().getFirst().endpoints()).hasSize(4);
  }

  private static DescriptionQueries queries(
      ConfigurationMapper.Result result, String dataSource, String endpoint) {
    return result.dataSources().stream()
        .filter(source -> source.name().equals(dataSource))
        .findFirst()
        .orElseThrow()
        .queries()
        .get(endpoint);
  }

  private static String tenant(String properties) {
    return STORES
        + """
          tenants:
            example:
              base: https://data.example.org/
              default-data-source: store
        """
        + properties.indent(6);
  }

  private static ConfigurationMapper.Result map(String yaml) throws IOException {
    var sources =
        new YamlPropertySourceLoader()
            .load("test", new ByteArrayResource(yaml.getBytes(StandardCharsets.UTF_8)));
    var binder = new Binder(ConfigurationPropertySources.from(sources));
    return ConfigurationMapper.map(binder.bind("spiegel", SpiegelProperties.class).get());
  }
}
