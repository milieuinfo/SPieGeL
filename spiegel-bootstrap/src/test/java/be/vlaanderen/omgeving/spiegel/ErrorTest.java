package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.HOST;
import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Story 4 of feature 001: errors in one predictable, safe format. */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({ErrorTest.Failing.class, ErrorTest.FailingFilter.class})
@ExtendWith(OutputCaptureExtension.class)
class ErrorTest {

  @TestConfiguration
  @RestController
  static class Failing {

    @GetMapping("/failing")
    String fail() {
      throw new IllegalStateException("secret detail");
    }
  }

  @TestConfiguration
  static class FailingFilter {

    @Bean
    Filter failingFilter() {
      return (request, response, chain) -> {
        if (((HttpServletRequest) request).getRequestURI().equals("/failing-filter")) {
          throw new ServletException("secret detail");
        }
        chain.doFilter(request, response);
      };
    }
  }

  @LocalServerPort private int port;

  @ParameterizedTest
  @ValueSource(
      strings = {"text/turtle", "text/html", "application/json", "image/png", "text/turtle;q=abc"})
  @DisplayName("AC-4.1 an error is problem+json, whatever the client accepts")
  void answersProblem(String accept) {
    assertProblem(new Http(port).get("/nothing", "Accept", accept), 404, "not-found");
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE", "OPTIONS", "PROPFIND"})
  @DisplayName("AC-4.6 a method other than GET and HEAD is refused with 405")
  void refusesOtherMethods(String method) {
    var response = new Http(port).send(method, HOST, "/id/organisatie/42");

    assertProblem(response, 405, "method-not-allowed");
    assertThat(header(response, "Allow")).isEqualTo("GET, HEAD");
  }

  @Test
  @DisplayName("AC-4.7 one log entry has the identifier of the error, the status and the duration")
  void logsRequestOnce(CapturedOutput output) {
    String identifier =
        assertProblem(new Http(port).get("/nothing?name=jan&_format=ttl"), 404, "not-found");

    assertThat(linesWith(output, identifier))
        .singleElement()
        .asString()
        .contains("GET /nothing?name&_format=ttl")
        .contains(" 404 ")
        .containsPattern("\\d+ ms")
        .doesNotContain("jan")
        .doesNotContain("127.0.0.1");
    assertThat(linesWith(output, "/nothing")).hasSize(1);
  }

  @Test
  @DisplayName("NFR-OPS-05 the log entry is one JSON object, with a field per property")
  void logsInStructuredFormat(CapturedOutput output) {
    String identifier =
        assertProblem(new Http(port).get("/nothing?name=jan&_format=ttl"), 404, "not-found");

    String entry = linesWith(output, identifier)[0];
    assertThat(JsonParserFactory.getJsonParser().parseMap(entry))
        .extractingByKey("http", InstanceOfAssertFactories.MAP)
        .containsEntry("request", Map.of("id", identifier, "method", "GET"))
        .containsEntry("response", Map.of("status_code", 404));
    assertThat(entry)
        .contains("\"original\":\"/nothing?name&_format=ttl\"")
        .containsPattern("\"event\":\\{\"duration\":\\d+}");
  }

  @Test
  @DisplayName("AC-4.8 an unexpected failure gives a generic 500, and the cause is in the log")
  void hidesUnexpectedFailure(CapturedOutput output) {
    var response = new Http(port).get("/failing");

    String identifier = assertProblem(response, 500, "internal-error");
    assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
    assertThat(response.body()).doesNotContain("secret", "Exception", "detail");
    assertThat(linesWith(output, identifier)).singleElement().asString().contains(" 500 ");
    assertThat(output).contains("secret detail");
  }

  @Test
  @DisplayName("AC-4.1, AC-4.8 a failure before Spring MVC gives the same problem, logged once")
  void answersProblemForFailingFilter(CapturedOutput output) {
    var response = new Http(port).get("/failing-filter");

    String identifier = assertProblem(response, 500, "internal-error");
    assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
    assertThat(linesWith(output, identifier)).singleElement().asString().contains(" 500 ");
  }

  @ParameterizedTest
  @ValueSource(strings = {"/id/a/<b>", "/id/a/b%2Fc", "/id/a/%zz"})
  @DisplayName("AC-4.1, AC-4.7 a path that Tomcat itself refuses gives a problem, logged once")
  void answersProblemForUnreadablePath(String path, CapturedOutput output) throws IOException {
    String response = new Http(port).raw(path);

    assertThat(response)
        .startsWith("HTTP/1.1 400")
        .contains("application/problem+json", "https://w3id.org/spiegel/problem/invalid-request")
        .contains("\"instance\":\"urn:uuid:");
    String identifier = response.replaceAll("(?s).*\"instance\":\"([^\"]+)\".*", "$1");
    assertThat(linesWith(output, identifier)).singleElement().asString().contains(" 400 ");
  }

  @Test
  @DisplayName("AC-4.6, AC-4.7 TRACE, which Tomcat refuses itself, is answered and logged the same")
  void refusesTrace(CapturedOutput output) {
    var response = new Http(port).send("TRACE", HOST, "/id/organisatie/42?name=jan");

    String identifier = assertProblem(response, 405, "method-not-allowed");
    assertThat(response.headers().allValues("Allow")).containsExactly("GET, HEAD");
    assertThat(linesWith(output, identifier))
        .singleElement()
        .asString()
        .contains("TRACE /id/organisatie/42?name 405");
  }

  @Test
  @DisplayName("AC-4.7 a path that Tomcat never serves is answered and logged the same")
  void logsProtectedPath(CapturedOutput output) {
    String identifier = assertProblem(new Http(port).get("/WEB-INF/x"), 404, "not-found");

    assertThat(linesWith(output, identifier))
        .singleElement()
        .asString()
        .contains("GET /WEB-INF/x 404");
  }

  @ParameterizedTest
  @ValueSource(strings = {"GET / HTTP/2.5", "GET / HTTP/1.1\r\nTransfer-Encoding: foo"})
  @DisplayName("AC-4.1 a request in an unknown version or encoding is the client's error")
  void blamesClientForUnknownProtocol(String request) throws IOException {
    assertThat(new Http(port).rawRequest(request))
        .contains(" 400 ", "https://w3id.org/spiegel/problem/invalid-request")
        .contains("Access-Control-Expose-Headers: Link, Location, Content-Location");
  }

  @Test
  @DisplayName("NFR-PRIV-02 a request that Tomcat refuses does not put its values in the log")
  void logsNoValuesOfRefusedRequest(CapturedOutput output) throws IOException {
    new Http(port).raw("/doc/organisatie/42?naam=<JanJanssens>");
    new Http(port).raw("/doc/organisatie/42?naam=JanJanssens%zz");

    assertThat(output).contains("GET /doc/organisatie/42").doesNotContain("JanJanssens");
    // Tomcat writes such an entry only once, so another test may have had it
    assertThat(LoggerFactory.getLogger("org.apache.coyote.http11.Http11Processor").isInfoEnabled())
        .isFalse();
  }

  @Test
  @DisplayName("NFR-OPEN-01 a browser may send any header from a script of another site")
  void answersPreflight() {
    var response =
        new Http(port)
            .send(
                "OPTIONS",
                HOST,
                "/doc/organisatie/42",
                "Origin",
                "https://site.example",
                "Access-Control-Request-Method",
                "GET",
                "Access-Control-Request-Headers",
                "accept");

    assertThat(response.statusCode()).isEqualTo(204);
    assertThat(header(response, "Access-Control-Allow-Origin")).isEqualTo("*");
    assertThat(header(response, "Access-Control-Allow-Methods")).isEqualTo("GET, HEAD");
    assertThat(header(response, "Access-Control-Allow-Headers")).isEqualTo("*");
  }

  private static String[] linesWith(CapturedOutput output, String text) {
    return output.toString().lines().filter(line -> line.contains(text)).toArray(String[]::new);
  }
}
