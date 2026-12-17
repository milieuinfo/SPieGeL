package be.vlaanderen.omgeving.spiegel;

import static be.vlaanderen.omgeving.spiegel.Http.HOST;
import static be.vlaanderen.omgeving.spiegel.Http.header;
import static be.vlaanderen.omgeving.spiegel.ProblemAssert.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/** How the domain of a request is found (feature 001, FR-1; ADR 0031, decision 6). */
class TenantMatchingTest {

  @Nested
  @SpringBootTest(
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = "spring.config.additional-location=classpath:two-domains.yml")
  class SeveralDomains {

    @LocalServerPort private int port;

    @Test
    @DisplayName("A domain is found by its host name, whatever the case and the port")
    void findsByHost() {
      for (String host : new String[] {HOST, "DATA.Example.org", HOST + ":8080"}) {
        assertThat(header(new Http(port).send("GET", host, "/id/organisatie/42"), "Location"))
            .isEqualTo("https://data.example.org/doc/organisatie/42");
      }
    }

    @Test
    @DisplayName("AC-1.8 a domain is found by its path prefix, which no response shows")
    void findsByPathPrefix() {
      for (String host : new String[] {"internal-node", HOST}) {
        var response = new Http(port).send("GET", host, "/prefixed/id/organisatie/42");

        assertThat(response.statusCode()).isEqualTo(303);
        assertThat(header(response, "Location"))
            .isEqualTo("https://prefixed.example.org/doc/organisatie/42");
      }
    }

    @Test
    @DisplayName("AC-2.8 a request that matches no domain gives 404, whatever the method")
    void refusesUnknownDomain() {
      Http http = new Http(port);

      assertProblem(http.send("GET", "unknown.example", "/id/a/1"), 404, "not-found");
      assertProblem(http.send("POST", "unknown.example", "/id/a/1"), 404, "not-found");
      assertProblem(http.send("GET", "unknown.example", "/"), 404, "not-found");
      assertProblem(http.send("GET", "unknown.example", "/prefix/id/a/1"), 404, "not-found");
      assertProblem(http.send("GET", "unknown.example", "/prefixed"), 404, "not-found");
    }

    @Test
    @DisplayName("An endpoint of one domain does not answer for another")
    void keepsDomainsApart() {
      Http http = new Http(port);

      assertProblem(http.get("/only-here/1"), 404, "not-found");
      assertProblem(http.send("POST", HOST, "/only-here/1"), 404, "not-found");
      assertThat(http.get("/prefixed/only-here/1").statusCode()).isEqualTo(303);
    }

    @Test
    @DisplayName("AC-1.10 a forwarded host name is ignored if it is not from the configured proxy")
    void ignoresForwardedHostOfStranger() {
      var response =
          new Http(port)
              .send("GET", "internal-node", "/id/organisatie/42", "X-Forwarded-Host", HOST);

      assertProblem(response, 404, "not-found");
    }
  }

  @Nested
  @ActiveProfiles("test")
  @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
  class SingleDomain {

    @LocalServerPort private int port;

    @Test
    @DisplayName("AC-5.9 a single domain without a rule answers for any host name")
    void answersEveryHost() {
      for (String host : new String[] {"localhost", "anything.example"}) {
        assertThat(header(new Http(port).send("GET", host, "/id/organisatie/42"), "Location"))
            .isEqualTo("https://data.example.org/doc/organisatie/42");
      }
    }
  }
}
