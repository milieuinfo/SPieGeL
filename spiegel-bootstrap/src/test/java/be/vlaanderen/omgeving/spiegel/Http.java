package be.vlaanderen.omgeving.spiegel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Sends requests to the SPieGeL under test, as a client or a reverse proxy would. Redirects are not
 * followed.
 */
record Http(int port) {

  /** The host name of the domain {@code example} in the test configurations. */
  static final String HOST = "data.example.org";

  private static final HttpClient CLIENT = HttpClient.newHttpClient();

  /** A {@code GET} for a path on {@link #HOST}, with extra headers as names and values. */
  HttpResponse<String> get(String path, String... headers) {
    return send("GET", HOST, path, headers);
  }

  HttpResponse<String> send(String method, String host, String path, String... headers) {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .header("Host", host);
    if (headers.length > 0) {
      request.headers(headers);
    }
    try {
      return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  static String header(HttpResponse<?> response, String name) {
    return response.headers().firstValue(name).orElse(null);
  }
}
