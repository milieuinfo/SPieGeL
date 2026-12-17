package be.vlaanderen.omgeving.spiegel;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

/** A SPARQL endpoint for tests, on a free port of this machine. It counts the requests it gets. */
final class StubSparqlEndpoint {

  private final AtomicInteger requests = new AtomicInteger();
  private final HttpServer server;

  StubSparqlEndpoint() {
    try {
      server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    server.createContext(
        "/sparql",
        exchange -> {
          requests.incrementAndGet();
          exchange.sendResponseHeaders(500, -1);
          exchange.close();
        });
    server.start();
  }

  String url() {
    return "http://localhost:" + server.getAddress().getPort() + "/sparql";
  }

  int requestCount() {
    return requests.get();
  }
}
