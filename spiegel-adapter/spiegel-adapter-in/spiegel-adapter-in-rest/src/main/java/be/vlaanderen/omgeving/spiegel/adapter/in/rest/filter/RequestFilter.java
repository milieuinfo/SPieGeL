package be.vlaanderen.omgeving.spiegel.adapter.in.rest.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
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

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    long start = System.nanoTime();
    response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*");
    response.setHeader(
        HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Link, Location, Content-Location");
    boolean answered = false;
    try {
      chain.doFilter(request, response);
      answered = true;
    } finally {
      log(request, answered ? response.getStatus() : 500, System.nanoTime() - start);
    }
  }

  private static void log(HttpServletRequest request, int status, long nanoseconds) {
    String entry =
        "%s %s %d %d ms %s"
            .formatted(
                request.getMethod(),
                // A refused request can hold anything, also characters that forge a log entry
                loggedUrl(request).replaceAll("[^\\x21-\\x7e]", "?"),
                status,
                TimeUnit.NANOSECONDS.toMillis(nanoseconds),
                identifier(request));
    if (status >= 500) {
      log.error(entry, (Throwable) request.getAttribute(FAILURE));
    } else {
      log.info(entry);
    }
  }

  private static String loggedUrl(HttpServletRequest request) {
    if (request.getQueryString() == null) {
      return String.valueOf(request.getRequestURI());
    }
    return Arrays.stream(request.getQueryString().split("&"))
        .map(
            parameter -> {
              String name = parameter.split("=", 2)[0];
              return LOGGED_VALUES.contains(name) ? parameter : name;
            })
        .collect(Collectors.joining("&", request.getRequestURI() + "?", ""));
  }
}
