package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.repository;

import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration.SparqlEndpointConfiguration;
import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import be.vlaanderen.omgeving.spiegel.model.exception.SourceFailedException;
import be.vlaanderen.omgeving.spiegel.model.exception.SourceTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.atlas.web.HttpException;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.GraphMemFactory;
import org.apache.jena.graph.GraphUtil;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.sparql.engine.http.QueryExceptionHTTP;
import org.apache.jena.sparql.exec.http.QueryExecutionHTTP;

/**
 * Describes resources with queries on one SPARQL endpoint, over the SPARQL 1.1 Protocol.
 *
 * <p>A query is sent as configured, with only {@code ?resource} filled in, so that the syntax of
 * one kind of store works too (ADR 0011). SPieGeL does not parse it.
 */
public class SparqlEndpointRepository implements ResourceRepository {

  private static final String RESOURCE = "resource";

  /**
   * The parts of a query in which a quote has a meaning of its own: IRIs, comments, escapes and the
   * four forms of a quoted string. A quote that belongs to none of them opens a string that is
   * never closed.
   */
  private static final Pattern QUOTED =
      Pattern.compile(
          """
          <[^<>"{}|^`\\\\\\x00-\\x20]*+>|\\#[^\\r\\n]*+|\\\\.\
          |(?<string>'{3}(?:[^'\\\\]++|\\\\.|'(?!''))*+'{3}\
          |"{3}(?:[^"\\\\]++|\\\\.|"(?!""))*+"{3}\
          |'(?:[^'\\\\\\r\\n]++|\\\\.)*+'\
          |"(?:[^"\\\\\\r\\n]++|\\\\.)*+"\
          |['"].*+)""",
          Pattern.DOTALL);

  private static final Pattern VARIABLE = Pattern.compile("[?$]" + RESOURCE + "(?!\\w)");

  private final SparqlEndpointConfiguration configuration;
  private final HttpClient httpClient;
  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  public SparqlEndpointRepository(SparqlEndpointConfiguration configuration) {
    this.configuration = configuration;
    // Without redirects, so that SPieGeL only contacts the configured address (NFR-SEC-06)
    this.httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
  }

  @Override
  public Optional<Graph> findByResource(
      UserContext userContext, SpResource resource, Profile profile) {
    // All queries are filled in before the first is sent, so that a faulty one costs nothing.
    List<String> queries = queries(resource, profile);
    Graph description = GraphMemFactory.createDefaultGraphSameTerm();
    for (String query : queries) {
      Graph result = run(query, resource.endpoint());
      GraphUtil.addInto(description, result);
      description.getPrefixMapping().setNsPrefixes(result.getPrefixMapping());
    }
    return description.isEmpty() ? Optional.empty() : Optional.of(description);
  }

  private List<String> queries(SpResource resource, Profile profile) {
    List<String> templates =
        configuration.queries().get(resource.endpoint()).byProfile().get(profile.name());
    List<String> queries = new ArrayList<>();
    for (String template : templates) {
      try {
        queries.add(fillIn(template, resource.uri()));
      } catch (RuntimeException e) {
        // Without the cause, because its message can hold the query.
        throw new IllegalStateException(
            "Query %d of profile '%s' of endpoint '%s' cannot be filled in: %s"
                .formatted(
                    queries.size() + 1,
                    profile.name(),
                    resource.endpoint(),
                    e.getClass().getSimpleName()));
      }
    }
    return queries;
  }

  /**
   * Fills in the resource as a term (NFR-SEC-04).
   *
   * @throws RuntimeException if {@code ?resource} is inside a quoted string. A URI with a quote
   *     could then end that string and change the query. Jena does not check this for an IRI.
   */
  private static String fillIn(String template, String uri) {
    Matcher quoted = QUOTED.matcher(template);
    while (quoted.find()) {
      if (quoted.group("string") != null && VARIABLE.matcher(quoted.group("string")).find()) {
        throw new IllegalArgumentException("?resource is inside a quoted string");
      }
    }
    ParameterizedSparqlString query = new ParameterizedSparqlString(template);
    query.setIri(RESOURCE, uri);
    return query.toString();
  }

  /**
   * Runs a query within the time-out, from connecting to the end of the answer. The request has the
   * same time-out, because cancelling does not close a connection on which no answer has started.
   * That one alone is not enough: it does not cover an answer that stops halfway.
   */
  private Graph run(String query, String endpoint) {
    Future<Graph> answer = executor.submit(() -> send(query));
    String failure = "Data source '%s' failed for endpoint '%s': ";
    try {
      return answer.get(configuration.timeout().toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      throw tooLate(endpoint);
    } catch (ExecutionException e) {
      for (Throwable cause = e; cause != null; cause = cause.getCause()) {
        if (cause instanceof HttpTimeoutException) {
          throw tooLate(endpoint);
        }
      }
      throw new SourceFailedException(
          failure.formatted(configuration.name(), endpoint) + reason(e.getCause()));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SourceFailedException(
          failure.formatted(configuration.name(), endpoint) + "interrupted");
    } finally {
      answer.cancel(true);
    }
  }

  private SourceTimeoutException tooLate(String endpoint) {
    return new SourceTimeoutException(
        "Data source '%s' did not answer within %d ms for endpoint '%s'"
            .formatted(configuration.name(), configuration.timeout().toMillis(), endpoint));
  }

  private Graph send(String query) {
    try (QueryExecution execution =
        QueryExecutionHTTP.service(configuration.url().toString())
            .httpClient(httpClient)
            .timeout(configuration.timeout().toMillis(), TimeUnit.MILLISECONDS)
            .queryString(query)
            .build()) {
      return execution.execConstruct().getGraph();
    }
  }

  /** What went wrong, without the messages of Jena and the store, which can hold the query. */
  private static String reason(Throwable failure) {
    StringBuilder reason = new StringBuilder();
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      reason.append(reason.isEmpty() ? "" : ", ").append(cause.getClass().getSimpleName());
      int status =
          switch (cause) {
            case QueryExceptionHTTP http -> http.getStatusCode();
            case HttpException http -> http.getStatusCode();
            default -> 0;
          };
      if (status > 0) {
        reason.append(" (HTTP status ").append(status).append(")");
      }
    }
    return reason.toString();
  }
}
