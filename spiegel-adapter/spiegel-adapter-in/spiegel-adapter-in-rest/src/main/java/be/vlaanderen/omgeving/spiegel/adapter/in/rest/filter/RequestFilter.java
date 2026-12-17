package be.vlaanderen.omgeving.spiegel.adapter.in.rest.filter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Does what every request needs: gives it an identifier, opens the response to scripts of other
 * sites (NFR-OPEN-01) and writes one log entry. Spring's own CORS support only answers requests
 * that have an {@code Origin} header, so that a cache could keep a response without the headers.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestFilter extends OncePerRequestFilter {

  private static final String IDENTIFIER = RequestFilter.class.getName() + ".identifier";
  private static final String FAILURE = RequestFilter.class.getName() + ".failure";

  /** The headers that let scripts of other sites read a response. */
  public static final Map<String, String> CORS =
      Map.of(
          HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*",
          HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Link, Location, Content-Location");

  /** The query parameters whose value may be logged (ADR 0018). Of others, only the name is. */
  private static final Set<String> LOGGED_VALUES =
      Set.of("_format", "_profile", "_page", "_property", "_inverse");

  /** The identifier of a request, as a {@code urn:uuid:} URI. It is also in the log. */
  public static String identifier(HttpServletRequest request) {
    if (request.getAttribute(IDENTIFIER) == null) {
      request.setAttribute(IDENTIFIER, "urn:uuid:" + UUID.randomUUID());
    }
    return (String) request.getAttribute(IDENTIFIER);
  }

  /** Adds the cause of an unexpected failure to the log entry of a request. */
  public static void logFailure(HttpServletRequest request, Throwable failure) {
    request.setAttribute(FAILURE, failure);
  }

  /** Writes the log entry of a request that was refused before it reached this filter. */
  public static void logRefused(HttpServletRequest request, int status, long nanoseconds) {
    if (request.getAttribute(IDENTIFIER) == null) {
      log(request, status, nanoseconds);
    }
  }

  /** An error outside the filters, such as a method that Tomcat refuses, only arrives here. */
  @Override
  protected boolean shouldNotFilterErrorDispatch() {
    return false;
  }

  /** The error of a request that has been through this filter is already in the log. */
  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return request.getAttribute(IDENTIFIER) != null;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    long start = System.nanoTime();
    CORS.forEach(response::setHeader);
    boolean answered = false;
    try {
      if (CorsUtils.isPreFlightRequest(request)) {
        response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET, HEAD");
        response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "*");
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
      } else {
        chain.doFilter(request, response);
      }
      answered = true;
    } finally {
      log(request, answered ? response.getStatus() : 500, System.nanoTime() - start);
    }
  }

  /** The fields have the names of the Elastic Common Schema. They hold no address (ADR 0018). */
  private static void log(HttpServletRequest request, int status, long nanoseconds) {
    // A refused request can hold anything, also characters that forge a log entry
    String url = loggedUrl(request).replaceAll("[^\\x21-\\x7e]", "?");
    String method = sent(request, RequestDispatcher.ERROR_METHOD, request.getMethod());
    log.atLevel(status >= 500 ? Level.ERROR : Level.INFO)
        .addKeyValue("http.request.id", identifier(request))
        .addKeyValue("http.request.method", method)
        .addKeyValue("url.original", url)
        .addKeyValue("http.response.status_code", status)
        .addKeyValue("event.duration", nanoseconds)
        .setCause((Throwable) request.getAttribute(FAILURE))
        .log(
            "{} {} {} {} ms {}",
            method,
            url,
            status,
            TimeUnit.NANOSECONDS.toMillis(nanoseconds),
            identifier(request));
  }

  private static String loggedUrl(HttpServletRequest request) {
    String path = sent(request, RequestDispatcher.ERROR_REQUEST_URI, request.getRequestURI());
    String query = sent(request, RequestDispatcher.ERROR_QUERY_STRING, request.getQueryString());
    if (query == null) {
      return String.valueOf(path);
    }
    return Arrays.stream(query.split("&"))
        .map(
            parameter -> {
              String name = parameter.split("=", 2)[0];
              return LOGGED_VALUES.contains(name) ? parameter : name;
            })
        .collect(Collectors.joining("&", path + "?", ""));
  }

  /** What the client sent, also if the request is now on its way to the error page. */
  private static String sent(HttpServletRequest request, String attribute, String current) {
    return request.getDispatcherType() == DispatcherType.ERROR
        ? (String) request.getAttribute(attribute)
        : current;
  }
}
