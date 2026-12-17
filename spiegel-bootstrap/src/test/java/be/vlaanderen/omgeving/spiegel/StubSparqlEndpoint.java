package be.vlaanderen.omgeving.spiegel;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.query.QueryParseException;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;

/**
 * A data source for tests, on a free port of this machine. At {@code /sparql} it runs queries on
 * the data in {@code data.ttl}, and keeps them. Its other paths each go wrong in their own way.
 */
final class StubSparqlEndpoint {

  /** In every error that this data source gives. No response of SPieGeL may hold it. */
  static final String SECRET = "secret-of-the-store";

  private final Model data = RDFDataMgr.loadModel("data.ttl");
  private final List<String> queries = new CopyOnWriteArrayList<>();
  private final HttpServer server;

  StubSparqlEndpoint() {
    try {
      server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    handle("/sparql", this::runQuery);
    handle("/failing", exchange -> answer(exchange, 500, "text/plain", SECRET.getBytes()));
    handle(
        "/garbage", exchange -> answer(exchange, 200, "text/turtle", (SECRET + " <").getBytes()));
    handle("/html", exchange -> answer(exchange, 200, "text/html", SECRET.getBytes()));
    handle(
        "/moved",
        exchange -> {
          exchange.getResponseHeaders().add("Location", base() + "/sparql");
          answer(exchange, 307, "text/plain", new byte[0]);
        });
    handle("/silent", exchange -> pause());
    handle(
        "/stalling",
        exchange -> {
          exchange.getResponseHeaders().add("Content-Type", "text/turtle");
          exchange.sendResponseHeaders(200, 0);
          exchange.getResponseBody().write("<https://data.example.org/id/a> a <".getBytes());
          exchange.getResponseBody().flush();
          pause();
        });
    server.start();
  }

  /** The address without a path. */
  String base() {
    return "http://localhost:" + server.getAddress().getPort();
  }

  String url() {
    return base() + "/sparql";
  }

  /** The queries that were run, in order. */
  List<String> queries() {
    return queries;
  }

  int requestCount() {
    return queries.size();
  }

  private void handle(String path, HttpHandler handler) {
    server.createContext(
        path,
        exchange -> {
          try (exchange) {
            handler.handle(exchange);
          }
        });
  }

  private void runQuery(HttpExchange exchange) throws IOException {
    String form =
        "GET".equals(exchange.getRequestMethod())
            ? exchange.getRequestURI().getRawQuery()
            : new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    String query =
        URLDecoder.decode(
            form.replaceFirst("^(?:.*&)?query=([^&]*).*$", "$1"), StandardCharsets.UTF_8);
    queries.add(query);
    ByteArrayOutputStream result = new ByteArrayOutputStream();
    try (QueryExecution execution = QueryExecutionFactory.create(query, data)) {
      Model description =
          execution.getQuery().isDescribeType()
              ? execution.execDescribe()
              : execution.execConstruct();
      RDFDataMgr.write(result, description, Lang.NTRIPLES);
    } catch (QueryParseException e) {
      answer(exchange, 400, "text/plain", (SECRET + query).getBytes());
      return;
    }
    answer(exchange, 200, "application/n-triples", result.toByteArray());
  }

  private static void answer(HttpExchange exchange, int status, String type, byte[] body)
      throws IOException {
    exchange.getResponseHeaders().add("Content-Type", type);
    exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
    exchange.getResponseBody().write(body);
  }

  private static void pause() {
    try {
      Thread.sleep(5_000);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
