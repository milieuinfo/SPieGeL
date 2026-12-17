package be.vlaanderen.omgeving.spiegel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration.DescriptionQueries;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration.SparqlEndpointConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.repository.SparqlEndpointRepository;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import be.vlaanderen.omgeving.spiegel.model.exception.SourceTimeoutException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SparqlEndpointConnectionTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "HTTP/1.1 200 OK\r\nContent-Type: text/turtle\r\nContent-Length: 99\r\n\r\n<a"
      })
  @DisplayName("AC-4.3 a connection on which the answer is too late is closed")
  void closesConnectionAfterTimeout(String answer) throws Exception {
    try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      var repository =
          new SparqlEndpointRepository(
              new SparqlEndpointConfiguration(
                  "store",
                  URI.create("http://localhost:" + server.getLocalPort() + "/sparql"),
                  Duration.ofMillis(300),
                  Map.of(
                      "example.description",
                      new DescriptionQueries(
                          Map.of("default", List.of("CONSTRUCT WHERE { ?resource ?p ?o }"))))));
      var resource =
          new SpResource(
              "https://data.example.org/id/",
              "organisatie/",
              "42",
              "https://data.example.org/doc/organisatie/42",
              Map.of(),
              "example.description");
      Thread request =
          Thread.startVirtualThread(
              () ->
                  assertThatThrownBy(
                          () ->
                              repository.findByResource(
                                  UserContext.ANONYMOUS, resource, new Profile("default")))
                      .isInstanceOf(SourceTimeoutException.class));
      try (Socket connection = server.accept()) {
        connection.setSoTimeout(3_000);
        connection.getOutputStream().write(answer.getBytes(StandardCharsets.US_ASCII));
        // Reads until SPieGeL closes the connection, and fails if it does not
        assertThat(connection.getInputStream().readAllBytes()).isNotEmpty();
      }
      request.join();
    }
  }
}
