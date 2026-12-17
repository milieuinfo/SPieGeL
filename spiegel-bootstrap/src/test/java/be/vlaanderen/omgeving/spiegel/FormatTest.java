package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.HOST;
import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFLanguages;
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

/** Story 3 of feature 001: choose the format. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "spring.config.additional-location=classpath:descriptions.yml")
class FormatTest {

  private static final String DOCUMENT = "https://data.example.org/doc/organisatie/42";

  private static final StubSparqlEndpoint STORE = new StubSparqlEndpoint();

  @LocalServerPort private int port;
  private Http http;

  @DynamicPropertySource
  static void store(DynamicPropertyRegistry registry) {
    registry.add("stub.base", STORE::base);
  }

  @BeforeEach
  void connect() {
    http = new Http(port);
    STORE.queries().clear();
  }

  @ParameterizedTest
  @CsvSource({
    "ttl, text/turtle",
    "jsonld, application/ld+json",
    "nt, application/n-triples",
    "rdf, application/rdf+xml",
    "rj, application/rdf+json",
  })
  @DisplayName(
      "AC-2.5, AC-3.1 to AC-3.3, AC-3.7 to AC-3.9 each format by Accept, suffix and _format")
  void describesInEachFormat(String extension, String mediaType) {
    String path = "/doc/organisatie/42";
    Model expected = read(http.get(path, "Accept", "text/turtle"));

    var negotiated = http.get(path, "Accept", mediaType);
    assertFormat(negotiated, mediaType, expected);
    assertThat(header(negotiated, "Vary")).isEqualTo("Accept");
    assertThat(header(negotiated, "Content-Location")).isEqualTo(DOCUMENT + "." + extension);

    for (String specific :
        List.of(
            path + "." + extension,
            path + "?_format=" + extension,
            path + "." + extension + "?_format=" + extension)) {
      for (String accept : List.of("text/turtle", "text/html", "text/turtle;q=abc")) {
        var response = http.get(specific, "Accept", accept);
        assertFormat(response, mediaType, expected);
        assertThat(header(response, "Vary")).isNull();
        assertThat(header(response, "Content-Location")).isNull();
      }
    }
  }

  private static void assertFormat(
      HttpResponse<String> response, String mediaType, Model expected) {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    assertThat(header(response, "Content-Type")).isEqualTo(mediaType);
    assertThat(read(response).isIsomorphicWith(expected)).as(response.body()).isTrue();
    assertThat(response.headers().allValues("Link"))
        .containsExactly(
            "<" + DOCUMENT + ".html>; rel=\"alternate\"; type=\"text/html\"",
            "<" + DOCUMENT + ".ttl>; rel=\"alternate\"; type=\"text/turtle\"",
            "<" + DOCUMENT + ".jsonld>; rel=\"alternate\"; type=\"application/ld+json\"",
            "<" + DOCUMENT + ".nt>; rel=\"alternate\"; type=\"application/n-triples\"",
            "<" + DOCUMENT + ".rdf>; rel=\"alternate\"; type=\"application/rdf+xml\"",
            "<" + DOCUMENT + ".rj>; rel=\"alternate\"; type=\"application/rdf+json\"");
  }

  @Test
  @DisplayName("FR-CN-08 without an Accept header, or with */*, the format is HTML (spike)")
  void prefersHtml() {
    for (var response :
        List.of(
            http.get("/doc/organisatie/42"), http.get("/doc/organisatie/42", "Accept", "*/*"))) {
      assertThat(header(response, "Content-Type")).isEqualTo("text/html;charset=UTF-8");
      assertThat(header(response, "Vary")).isEqualTo("Accept");
      assertThat(header(response, "Content-Location")).isEqualTo(DOCUMENT + ".html");
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          application/ld+json;q=0.5, text/turtle;q=0.9                         | text/turtle
          application/rdf+xml, application/ld+json                             | application/ld+json
          application/ld+json; profile="http://www.w3.org/ns/json-ld#compacted" | application/ld+json
          """)
  @DisplayName("AC-3.5, AC-3.6, AC-3.16 quality, then SPieGeL's preference; a profile is ignored")
  void weighsAccept(String accept, String mediaType) {
    var response = http.get("/doc/organisatie/42", "Accept", accept);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(header(response, "Content-Type")).isEqualTo(mediaType);
  }

  @Test
  @DisplayName("AC-1.8 the path prefix of a domain appears in no header")
  void hidesPathPrefix() {
    var response = http.send("GET", "internal-node", "/defaults/doc/organisatie/42");

    assertThat(header(response, "Content-Location")).isEqualTo(DOCUMENT + ".html");
    assertThat(response.headers().allValues("Link"))
        .hasSize(6)
        .allMatch(link -> link.startsWith("<" + DOCUMENT + "."));
  }

  @Test
  @DisplayName("FR-3 a suffix also works after a path of several segments")
  void readsSuffixAfterSeveralSegments() {
    var response = http.get("/deep/organisatie/42.nt");

    assertThat(header(response, "Content-Type")).isEqualTo("application/n-triples");
    assertThat(header(response, "Content-Disposition")).isEqualTo("inline; filename=\"42.nt\"");
    assertThat(response.headers().allValues("Link"))
        .first()
        .asString()
        .startsWith("<https://data.example.org/deep/organisatie/42.html>");
    assertThat(response.body()).contains("<https://data.example.org/id/organisatie/42>");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/doc/organisatie/42",
        "/doc/organisatie/42.jsonld",
        "/doc/organisatie/42?_format=xyz",
        "/doc/organisatie/43.rdf",
        "/doc/organisatie/999",
        "/failing/1",
        "/nothing"
      })
  @DisplayName("AC-3.10 HEAD gives the status and headers of GET, without a body")
  void answersHead(String path) {
    var get = http.get(path);
    var head = http.send("HEAD", HOST, path);

    assertThat(head.statusCode()).isEqualTo(get.statusCode());
    assertThat(headers(head)).isEqualTo(headers(get));
    if (get.statusCode() == 200) {
      assertThat(header(head, "Content-Length")).isNotNull();
    }
    assertThat(head.body()).isEmpty();
  }

  private static Map<String, List<String>> headers(HttpResponse<?> response) {
    Map<String, List<String>> headers = new HashMap<>(response.headers().map());
    headers.remove("date");
    // Says how a body is sent, and a response to HEAD has none
    headers.remove("transfer-encoding");
    return headers;
  }

  @ParameterizedTest
  @ValueSource(strings = {"image/png", "application/json"})
  @DisplayName("AC-3.11 a format that SPieGeL does not offer gives 406, without a query")
  void refusesOtherFormats(String accept) {
    var response = http.get("/doc/organisatie/42", "Accept", accept);

    assertProblem(response, 406, "not-acceptable");
    assertThat(header(response, "Vary")).isEqualTo("Accept");
    assertThat(STORE.requestCount()).isZero();
  }

  @Test
  @DisplayName("AC-3.12 an unknown _format gives 406")
  void refusesUnknownFormat() {
    for (String value : List.of("xyz", "", "TTL")) {
      var response = http.get("/doc/organisatie/42?_format=" + value);
      assertProblem(response, 406, "not-acceptable");
      assertThat(header(response, "Vary")).isNull();
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/doc/organisatie/42.ttl?_format=nt",
        "/doc/organisatie/42.ttl?_format=xyz",
        "/doc/organisatie/42?_format=%zz"
      })
  @DisplayName("AC-3.13 a suffix and a _format that disagree give 400, and so does a broken query")
  void refusesContradiction(String path) throws Exception {
    // Java's HTTP client refuses to send a broken percent-encoding
    if (path.contains("%zz")) {
      assertThat(http.raw(path))
          .startsWith("HTTP/1.1 400")
          .contains("https://w3id.org/spiegel/problem/invalid-request");
    } else {
      assertProblem(http.get(path), 400, "invalid-request");
    }
    assertThat(STORE.requestCount()).isZero();
  }

  @ParameterizedTest
  @CsvSource({
    "/doc/organisatie/43.rdf, text/turtle, false",
    "/doc/organisatie/43?_format=rdf, text/turtle, false",
    "/doc/organisatie/43, application/rdf+xml, true",
    "/doc/organisatie/44.rdf, text/turtle, false",
  })
  @DisplayName("AC-3.14 a description that RDF/XML cannot express gives 406 with a detail")
  void refusesImpossibleRdfXml(String path, String accept, boolean varies) {
    var response = http.get(path, "Accept", accept);

    assertProblem(response, 406, "not-acceptable");
    assertThat(response.body())
        .contains("\"detail\":\"The description cannot be expressed in RDF/XML.\"");
    assertThat(header(response, "Vary")).isEqualTo(varies ? "Accept" : null);
  }

  @Test
  @DisplayName("AC-3.15 if RDF/XML was negotiated, the next acceptable format is used instead")
  void fallsBackFromRdfXml() {
    var response =
        http.get("/doc/organisatie/43", "Accept", "application/rdf+xml, text/turtle;q=0.5");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(header(response, "Content-Type")).isEqualTo("text/turtle");
    assertThat(header(response, "Content-Location"))
        .isEqualTo("https://data.example.org/doc/organisatie/43.ttl");
    assertThat(response.body()).contains("Drieënveertig");
  }

  @Test
  @DisplayName("AC-3.17 an Accept header that cannot be read gives 400")
  void refusesUnreadableAccept() {
    assertProblem(
        http.get("/doc/organisatie/42", "Accept", "text/turtle;q=abc"), 400, "invalid-request");
  }

  private static Model read(HttpResponse<String> response) {
    Lang lang = RDFLanguages.contentTypeToLang(header(response, "Content-Type"));
    Model model = ModelFactory.createDefaultModel();
    RDFDataMgr.read(model, new StringReader(response.body()), null, lang);
    return model;
  }
}
