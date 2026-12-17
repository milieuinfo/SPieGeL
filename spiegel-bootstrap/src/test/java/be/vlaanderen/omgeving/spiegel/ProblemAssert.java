package be.vlaanderen.omgeving.spiegel;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Map;
import org.springframework.boot.json.JsonParserFactory;

/** Checks what every error has in common (AC-4.1, ADR 0016). */
final class ProblemAssert {

  private static final String UUID = "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}";

  private ProblemAssert() {}

  /** Checks the response, and returns the request identifier. */
  static String assertProblem(HttpResponse<String> response, int status, String type) {
    assertThat(response.statusCode()).as(response.uri().toString()).isEqualTo(status);
    assertThat(Http.header(response, "Content-Type")).isEqualTo("application/problem+json");
    assertThat(Http.header(response, "Access-Control-Allow-Origin")).isEqualTo("*");
    Map<String, Object> problem = JsonParserFactory.getJsonParser().parseMap(response.body());
    assertThat(problem)
        .containsEntry("type", "https://w3id.org/spiegel/problem/" + type)
        .containsEntry("status", status)
        .containsKey("title");
    assertThat(problem.get("instance")).asString().matches("urn:uuid:" + UUID);
    return problem.get("instance").toString();
  }
}
