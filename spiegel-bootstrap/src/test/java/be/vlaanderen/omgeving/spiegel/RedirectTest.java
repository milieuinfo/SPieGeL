package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.HOST;
import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Story 1 of feature 001: look up a thing by its identifier. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "spring.config.additional-location=classpath:one-domain.yml")
class RedirectTest {

  private static final StubSparqlEndpoint STORE = new StubSparqlEndpoint();

  @LocalServerPort private int port;
  private Http http;

  @DynamicPropertySource
  static void store(DynamicPropertyRegistry registry) {
    registry.add("stub.url", STORE::url);
  }

  @BeforeEach
  void connect() {
    http = new Http(port);
  }

  @AfterEach
  void noQueryIsEverSent() {
    assertThat(STORE.requestCount()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"text/turtle", "text/html", "*/*", "image/png", "not a media type"})
  @DisplayName("AC-1.1, AC-1.2 an id URI redirects with 303, for any Accept and without a query")
  void redirectsToDocument(String accept) {
    var response = http.get("/id/organisatie/42", "Accept", accept);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(header(response, "Location"))
        .isEqualTo("https://data.example.org/doc/organisatie/42");
    assertThat(header(response, "Access-Control-Allow-Origin")).isEqualTo("*");
    assertThat(header(response, "Access-Control-Expose-Headers"))
        .contains("Link", "Location", "Content-Location");
    assertThat(response.body()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    // AC-1.3 the query string is carried over
    "/id/organisatie/42?_format=ttl, https://data.example.org/doc/organisatie/42?_format=ttl",
    "/id/organisatie/42?a=%20b&c, https://data.example.org/doc/organisatie/42?a=%20b&c",
    // AC-1.9 and so is a format suffix
    "/id/organisatie/42.ttl, https://data.example.org/doc/organisatie/42.ttl",
    "/id/organisatie/42.jsonld?x=1, https://data.example.org/doc/organisatie/42.jsonld?x=1",
    "/number/organisatie/42.rj, https://data.example.org/doc/organisatie/42.rj",
    "/eli/besluit/2026/1.nt, https://data.example.org/doc/eli/besluit/2026/1.nt",
    // a dot that is not a format suffix belongs to the value
    "/id/organisatie/a.b, https://data.example.org/doc/organisatie/a.b",
    // values are passed on as they were sent
    "/id/organisatie/a%20b%2C(c), https://data.example.org/doc/organisatie/a%20b%2C(c)",
    "/id/organisatie/a%3E, https://data.example.org/doc/organisatie/a%3E",
    "/eli/besluit/2026/1, https://data.example.org/doc/eli/besluit/2026/1",
    // the most specific endpoint wins
    "/id/emissie/5, https://data.example.org/emission/5",
    "/id/emissie/5.ttl, https://data.example.org/emission/5.ttl",
    // a location can be anywhere, and have a query and a fragment of its own
    "/elsewhere/5.ttl?x=1, https://other.example/find.ttl?id=5&x=1#top",
  })
  @DisplayName("AC-1.3, AC-1.9 the query string and a format suffix are carried over")
  void fillsInLocation(String path, String location) {
    var response = http.get(path);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(header(response, "Location")).isEqualTo(location);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/number/organisatie/abc",
        "/number/organisatie/abc.ttl",
        "/id/organisatie/42/",
        "/id/organisatie/",
        "/id//42",
        "/eli/besluit/",
        "/eli",
        "/eli/",
        "/eli/.ttl",
        "/id/organisatie/.ttl",
        "/id/organisatie/42%2Ettl",
        "/number/organisatie/42;x=1",
        "/",
        "/error",
        "/nothing"
      })
  @DisplayName("AC-1.4, AC-1.6 a path that no endpoint answers gives 404, also with a final slash")
  void answersNotFound(String path) {
    assertProblem(http.get(path), 404, "not-found");
  }

  @Test
  @DisplayName("AC-1.5 the location comes from the configured base, not from the request")
  void usesConfiguredBase() {
    var response =
        http.send(
            "GET",
            "internal-node:8080",
            "/id/organisatie/42",
            "X-Forwarded-Host",
            HOST,
            "X-Forwarded-Proto",
            "http");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(header(response, "Location"))
        .isEqualTo("https://data.example.org/doc/organisatie/42");
  }

  @Test
  @DisplayName("AC-3.10 HEAD gives the same status and headers as GET")
  void answersHead() {
    var response = http.send("HEAD", HOST, "/id/organisatie/42");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(header(response, "Location"))
        .isEqualTo("https://data.example.org/doc/organisatie/42");
  }
}
