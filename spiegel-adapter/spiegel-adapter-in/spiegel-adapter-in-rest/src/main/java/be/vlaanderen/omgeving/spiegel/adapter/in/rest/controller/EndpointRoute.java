package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.PathTemplate;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemException;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemType;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.HttpRequestMethodNotSupportedException;

/**
 * A route of an endpoint whose URLs can end in a format suffix. Each format has a route of its own,
 * next to the one without a suffix (plan of feature 001, choice 1).
 *
 * @param format the format of this route, or {@code null} for the route without a suffix
 */
record EndpointRoute(TenantConfiguration tenant, PathTemplate path, RdfFormat format) {

  private static final List<String> METHODS = List.of("GET", "HEAD");

  /**
   * What a request asked for.
   *
   * @param path the path on the tenant's public address, as sent but without a format suffix
   * @param variables the values of the variables, as sent
   * @param format the format of the suffix, or {@code null} if there was none
   */
  record Requested(String path, Map<String, String> variables, RdfFormat format) {}

  /** The pattern to register with Spring MVC. */
  String pattern() {
    return tenant.match().pathPrefix() + path + (format == null ? "" : format.suffix());
  }

  /**
   * Reads a request that Spring MVC has matched to this route. The values are read from the path as
   * sent, still percent-encoded, because Spring only gives them decoded.
   *
   * @throws HttpRequestMethodNotSupportedException for a method other than {@code GET} and {@code
   *     HEAD}. The routes do not name their methods to Spring, because its own {@code 405} does not
   *     look at the tenant.
   * @throws ProblemException with {@code not-found}, if this is not a URL of the endpoint after all
   */
  Requested read(HttpServletRequest request) throws HttpRequestMethodNotSupportedException {
    if (!METHODS.contains(request.getMethod())) {
      throw new HttpRequestMethodNotSupportedException(request.getMethod(), METHODS);
    }
    String sent = request.getRequestURI().substring(tenant.match().pathPrefix().length());
    // Spring leaves out what follows a semicolon when it matches, so a pattern would not hold.
    if (sent.contains(";")) {
      throw notFound();
    }
    RdfFormat suffix = path.endsInSeveralSegments() ? suffixOf(sent) : format;
    if (suffix != null) {
      // A suffix that is sent percent-encoded matches the route, but is not one.
      if (!sent.endsWith(suffix.suffix())) {
        throw notFound();
      }
      sent = sent.substring(0, sent.length() - suffix.suffix().length());
    }
    Map<String, String> variables = path.read(sent);
    if (variables.values().stream().anyMatch(value -> value.isEmpty() || value.endsWith("/"))) {
      throw notFound();
    }
    return new Requested(sent, variables, suffix);
  }

  private static RdfFormat suffixOf(String path) {
    for (RdfFormat format : RdfFormat.values()) {
      if (path.endsWith(format.suffix())) {
        return format;
      }
    }
    return null;
  }

  private static ProblemException notFound() {
    return new ProblemException(ProblemType.NOT_FOUND);
  }
}
