package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.header;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Spike: the HTML page of a description (ADR 0027). */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "spring.config.additional-location=classpath:descriptions.yml")
class HtmlTest {

  private static final String DOCUMENT = "https://data.example.org/doc/organisatie/42";

  private static final Pattern JSON_LD =
      Pattern.compile("<script type=\"application/ld\\+json\">(.*?)</script>", Pattern.DOTALL);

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
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/doc/organisatie/42.html",
        "/doc/organisatie/42?_format=html",
        "/doc/organisatie/42"
      })
  @DisplayName("FR-HTML-01 a page by suffix, by _format and for a browser")
  void servesPage(String path) {
    var response = http.get(path, "Accept", "text/html,application/xhtml+xml,*/*;q=0.8");

    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    assertThat(header(response, "Content-Type")).isEqualTo("text/html;charset=UTF-8");
    assertThat(header(response, "Content-Security-Policy")).contains("default-src 'none'");
    assertThat(response.body()).startsWith("<!DOCTYPE html>");
  }

  @Test
  @DisplayName("FR-HTML-01, FR-HTML-10 the label is the title, and a link has the label of its IRI")
  void showsLabels() {
    String page = http.get("/doc/organisatie/42.html").body();

    assertThat(page)
        .contains("<title>Voorbeeld</title>", "<h1 lang=\"nl\">Voorbeeld</h1>")
        .contains("about=\"https://data.example.org/id/organisatie/42\"")
        .containsPattern("<a href=\"https://data.example.org/id/organisatie/7\"[^>]*>Zeven</a>");
  }

  @Test
  @DisplayName("NFR-UI-03 the stylesheet is a file of its own, and nothing else is served")
  void servesStylesheet() {
    var css = http.get("/_spiegel/spiegel.css");

    assertThat(css.statusCode()).isEqualTo(200);
    assertThat(header(css, "Content-Type")).startsWith("text/css");
    assertThat(http.get("/_spiegel/../application.yml").statusCode()).isNotEqualTo(200);
    assertThat(http.get("/templates/resource.html").statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("FR-HTML-05 the page's own link to the resource is not an incoming relation")
  void keepsDocumentApart() {
    String page = http.get("/doc/organisatie/42.html").body();

    assertThat(page.substring(page.indexOf("About this page"))).contains("primaryTopic");
    assertThat(page).doesNotContain("Incoming relations");
  }

  @Test
  @DisplayName("FR-HTML-07 geometries are in the page as WKT, for the map island to read")
  void writesGeometries() {
    var response = http.get("/doc/organisatie/46.html");
    String page = response.body();

    assertThat(page)
        .contains(
            "data-wkt=\"POINT(4.0 51.0)\"", "data-wkt=\"POLYGON((4 51, 4.1 51, 4.1 51.1, 4 51))\"")
        .contains("<script src=\"/_spiegel/map.js\" defer></script>")
        .contains("POINT(150000 200000)", "not on the map");
    assertThat(page)
        .doesNotContain("data-wkt=\"&lt;http://www.opengis.net/def/crs/EPSG/0/31370&gt;");
    assertThat(header(response, "Content-Security-Policy"))
        .contains("script-src 'self'", "img-src 'self' https://tile.openstreetmap.org");
    assertThat(http.get("/_spiegel/leaflet/leaflet.js").statusCode()).isEqualTo(200);
    assertThat(http.get("/_spiegel/map.js").statusCode()).isEqualTo(200);
  }

  @Test
  @DisplayName("FR-HTML-07 a page without a geometry has no map and loads no script")
  void leavesOutMap() {
    assertThat(http.get("/doc/organisatie/42.html").body())
        .doesNotContain("data-map", "<script src");
  }

  @Test
  @DisplayName("FR-HTML-12 ?lang= chooses the language of the labels")
  void choosesLanguage() {
    String page = http.get("/doc/organisatie/42.html?lang=en").body();

    assertThat(page).contains("<title>Example</title>", "<h1 lang=\"en\">Example</h1>");
  }

  @Test
  @DisplayName("FR-HTML-04 the page links to the RDF formats and holds its description as JSON-LD")
  void carriesData() {
    String page = http.get("/doc/organisatie/42.html").body();

    assertThat(page)
        .contains(
            "<link rel=\"alternate\" type=\"text/turtle\" href=\"" + DOCUMENT + ".ttl\"",
            "<link rel=\"alternate\" type=\"application/ld+json\" href=\""
                + DOCUMENT
                + ".jsonld\"");
    Model turtle = read(http.get("/doc/organisatie/42.ttl").body(), "TTL");
    assertThat(read(jsonLd(page), "JSON-LD").isIsomorphicWith(turtle)).isTrue();
  }

  @Test
  @DisplayName("NFR-SEC-05 text from the data is escaped, also in the JSON-LD")
  void escapesData() {
    HttpResponse<String> response = http.get("/doc/organisatie/45.html");
    String page = response.body();

    assertThat(page)
        .doesNotContain("<b>", "<script>alert")
        .contains("&lt;b&gt;bold&lt;/b&gt; &amp;");
    assertThat(page.split("</script>", -1)).hasSize(2);
    assertThat(read(jsonLd(page), "JSON-LD").listObjects().toList().toString())
        .contains("</script><script>alert(1)</script>");
  }

  private static String jsonLd(String page) {
    Matcher matcher = JSON_LD.matcher(page);
    assertThat(matcher.find()).as(page).isTrue();
    return matcher.group(1);
  }

  private static Model read(String body, String language) {
    return ModelFactory.createDefaultModel()
        .read(new StringReader(body), "https://data.example.org/", language);
  }
}
