package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.HOST;
import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
  @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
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
    String response = rawRequest(path);

    assertThat(response)
        .startsWith("HTTP/1.1 400")
        .contains("application/problem+json", "https://w3id.org/spiegel/problem/invalid-request")
        .contains("\"instance\":\"urn:uuid:");
    String identifier = response.replaceAll("(?s).*\"instance\":\"([^\"]+)\".*", "$1");
    assertThat(linesWith(output, identifier)).singleElement().asString().contains(" 400 ");
  }

  private static String[] linesWith(CapturedOutput output, String text) {
    return output.toString().lines().filter(line -> line.contains(text)).toArray(String[]::new);
  }

  /** Sends a path that Java's HTTP client would refuse to send. */
  private String rawRequest(String path) throws IOException {
    try (Socket socket = new Socket("localhost", port)) {
      String request =
          "GET " + path + " HTTP/1.1\r\nHost: " + HOST + "\r\nConnection: close\r\n\r\n";
      socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
      return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
