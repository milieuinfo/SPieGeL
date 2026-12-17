package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Stories 2, 4 and 5 of feature 001: the description of a resource, in Turtle. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.config.additional-location=classpath:descriptions.yml",
      // For one request at a time, if SPieGeL would still use a pool of threads
      "server.tomcat.threads.max=1",
      "server.tomcat.threads.min-spare=1"
    })
@ExtendWith(OutputCaptureExtension.class)
class DescriptionTest {

  private static final String PREFIXES =
      """
      PREFIX dct: <http://purl.org/dc/terms/>
      PREFIX ex: <https://example.org/ns/>
      PREFIX foaf: <http://xmlns.com/foaf/0.1/>
      PREFIX org: <https://data.example.org/id/organisatie/>
      PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
      PREFIX skos: <http://www.w3.org/2004/02/skos/core#>
      PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>
      """;

  private static final String LINKS_OF_42 =
      """
      <https://data.example.org/doc/organisatie/42> foaf:primaryTopic org:42 .
      org:42 foaf:page <https://data.example.org/doc/organisatie/42> .
      """;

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
  @ValueSource(strings = {"/doc/organisatie/42", "/defaults/doc/organisatie/42"})
  @DisplayName(
      "AC-2.1 to AC-2.5, AC-5.1 the default description: own triples, three levels of blank nodes,"
          + " labels and types of linked resources, the links to the document, and nothing else")
  void describesWithDefaultQueries(String path) {
    assertDescription(
        http.get(path, "Accept", "text/turtle"),
        LINKS_OF_42
            + """
            org:42 a ex:Organisation ;
              rdfs:label "Voorbeeld"@nl , "Example"@en ;
              ex:number 1 , "01"^^xsd:integer ;
              ex:partner org:7 ;
              ex:address [
                ex:level 1 ;
                ex:region org:8 ;
                ex:next [ ex:level 2 ; ex:next [ ex:level 3 ; ex:next [] ] ]
              ] .
            org:7 a ex:Organisation ;
              rdfs:label "Zeven" ; skos:prefLabel "Seven" ; dct:title "Title of seven" .
            org:8 a ex:Region ; rdfs:label "Acht" .
            """);
  }

  @Test
  @DisplayName("AC-1.7 without a redirect endpoint, an id URI gives 404 and its document is served")
  void describesWithoutRedirectEndpoint() {
    assertProblem(http.get("/id/organisatie/42"), 404, "not-found");
    assertThat(http.get("/doc/organisatie/42").statusCode()).isEqualTo(200);
  }

  @Test
  @DisplayName("AC-2.6 a resource about which the queries return nothing gives 404")
  void answersNotFoundForEmptyDescription() {
    assertProblem(http.get("/doc/organisatie/999"), 404, "not-found");
    assertThat(STORE.requestCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("AC-2.9, AC-5.2 an endpoint with its own resource URI and queries uses those")
  void describesResourceWithHashUri() {
    assertDescription(
        http.get("/doc/emissie/5", "Accept", "text/turtle"),
        """
        <https://other.example/emissie/5#id> rdfs:label "Emission five" ;
          foaf:page <https://data.example.org/doc/emissie/5> .
        <https://data.example.org/doc/emissie/5>
          foaf:primaryTopic <https://other.example/emissie/5#id> .
        """);
  }

  @Test
  @DisplayName("AC-1.5, AC-2.10 the subject has the configured base and is encoded as sent")
  void queriesSubjectAsSent() {
    var response =
        http.send(
            "GET",
            "internal-node:8080",
            "/defaults/doc/organisatie/a%20b",
            "Accept",
            "text/turtle");

    assertDescription(
        response,
        """
        <https://data.example.org/id/organisatie/a%20b> rdfs:label "Percent-encoded" ;
          foaf:page <https://data.example.org/doc/organisatie/a%20b> .
        <https://data.example.org/doc/organisatie/a%20b>
          foaf:primaryTopic <https://data.example.org/id/organisatie/a%20b> .
        """);
  }

  @Test
  @DisplayName("AC-2.11, AC-5.8 the queries of the default profile define the description")
  void returnsWhateverQueriesReturn() {
    assertDescription(
        http.get("/full/42", "Accept", "text/turtle"),
        """
        <https://data.example.org/full/42> foaf:primaryTopic org:42 .
        org:42 foaf:page <https://data.example.org/full/42> .
        org:7 a ex:Organisation ;
          rdfs:label "Zeven" ; skos:prefLabel "Seven" ; dct:title "Title of seven" ;
          ex:note "not part of a default description of 42" ;
          ex:partner org:42 , org:99 .
        [] ex:level 1 ; ex:region org:8 ; ex:next [] .
        [] ex:level 4 .
        """);
    assertThat(STORE.requestCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("AC-2.12 a resource to which others refer, without triples of its own, is described")
  void describesResourceWithIncomingRelationsOnly() {
    assertDescription(
        http.get("/full/99", "Accept", "text/turtle"),
        """
        org:7 ex:partner org:99 .
        <https://data.example.org/full/99> foaf:primaryTopic org:99 .
        org:99 foaf:page <https://data.example.org/full/99> .
        """);
  }

  @Test
  @DisplayName("AC-5.12 a domain replaces the default queries")
  void usesDefaultQueriesOfDomain() {
    assertDescription(
        http.get("/replaced/doc/organisatie/42", "Accept", "text/turtle"),
        LINKS_OF_42 + "org:42 a ex:Organisation .");
  }

  @Test
  @DisplayName("FR-URI-07 a resource that is its own document has no links to itself")
  void addsNoLinksToSameUri() {
    assertDescription(
        http.get("/id/same/1", "Accept", "text/turtle"),
        "<https://data.example.org/id/same/1> a <https://data.example.org/id/same/1> .");
  }

  @Test
  @DisplayName("FR-2 a description can come from a DESCRIBE query")
  void describesWithDescribe() {
    assertThat(http.get("/describe/7").body()).contains("Title of seven");
  }

  @Test
  @DisplayName("AC-5.1 the default endpoints that are not built yet give 404")
  void answersNotFoundForLaterKinds() {
    assertProblem(http.get("/defaults/sparql"), 404, "not-found");
    assertProblem(http.get("/defaults/"), 404, "not-found");
  }

  @ParameterizedTest
  @ValueSource(strings = {"failing", "garbage", "html", "moved", "down"})
  @DisplayName("AC-4.2, AC-4.5 a data source that fails gives 502, and says nothing of the cause")
  void answersSourceError(String endpoint, CapturedOutput output) {
    assertSourceProblem(http.get("/" + endpoint + "/1"), 502, "source-error");
    assertThat(output)
        .contains("example." + endpoint)
        .doesNotContain(StubSparqlEndpoint.SECRET, "CONSTRUCT");
  }

  @ParameterizedTest
  @ValueSource(strings = {"silent", "stalling"})
  @DisplayName("AC-4.3, AC-4.5 a data source that does not answer in full in time gives 504")
  void answersSourceTimeout(String endpoint) {
    long start = System.nanoTime();

    assertSourceProblem(http.get("/" + endpoint + "/1"), 504, "source-timeout");
    assertThat((System.nanoTime() - start) / 1_000_000).isBetween(300L, 3_000L);
  }

  @Test
  @DisplayName(
      "AC-4.4, AC-4.9 a query that the data source refuses gives 502, not a partial answer")
  void answersSourceErrorForRefusedQuery(CapturedOutput output) {
    var response = http.get("/refused/42");

    assertSourceProblem(response, 502, "source-error");
    assertThat(STORE.requestCount()).isEqualTo(2);
    assertThat(logEntry(output, response)).contains("example.refused", "'store'", "400");
    assertThat(output).doesNotContain("CONSTRUCT", "no SPARQL");
  }

  @Test
  @DisplayName("Reliability: a request that waits for a data source does not hold up the others")
  void answersWhileDataSourceIsSlow() throws Exception {
    var slow = CompletableFuture.supplyAsync(() -> http.get("/silent/1"));
    Thread.sleep(50);

    var redirect = http.send("GET", "internal-node", "/defaults/id/organisatie/42");

    assertThat(redirect.statusCode()).isEqualTo(303);
    assertThat(slow).isNotDone();
    assertThat(slow.get().statusCode()).isEqualTo(504);
  }

  @ParameterizedTest
  @ValueSource(strings = {"unusable", "quoted", "quoted-long", "unclosed"})
  @DisplayName("AC-4.9 a query that SPieGeL itself cannot use gives 500, and is not sent")
  void answersInternalErrorForUnusableQuery(String endpoint, CapturedOutput output) {
    var response = http.get("/" + endpoint + "/4'2");

    assertSourceProblem(response, 500, "internal-error");
    assertThat(STORE.requestCount()).isZero();
    assertThat(output).contains("example." + endpoint).doesNotContain("CONSTRUCT");
  }

  private static void assertSourceProblem(HttpResponse<String> response, int status, String type) {
    assertProblem(response, status, type);
    assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
    assertThat(response.body()).doesNotContain(StubSparqlEndpoint.SECRET, "CONSTRUCT", "WHERE");
  }

  /** The log entry of a request, with the line after it, which names the cause. */
  private static String logEntry(CapturedOutput output, HttpResponse<String> response) {
    String identifier = response.body().replaceAll("(?s).*(urn:uuid:[0-9a-f-]+).*", "$1");
    String fromEntry = output.toString().substring(output.toString().indexOf(identifier));
    return fromEntry.lines().filter(line -> !line.isBlank()).limit(2).reduce("", String::concat);
  }

  private static void assertDescription(HttpResponse<String> response, String expected) {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    assertThat(header(response, "Content-Type")).startsWith("text/turtle");
    Model description = read(response.body());
    assertThat(description.isIsomorphicWith(read(PREFIXES + expected)))
        .as(response.body())
        .isTrue();
  }

  private static Model read(String turtle) {
    Model model = ModelFactory.createDefaultModel();
    RDFDataMgr.read(model, new StringReader(turtle), null, Lang.TURTLE);
    return model;
  }
}
