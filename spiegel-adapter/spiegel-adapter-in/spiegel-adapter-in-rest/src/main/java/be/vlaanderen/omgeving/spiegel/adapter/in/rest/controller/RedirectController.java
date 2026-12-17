package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.UriTemplate;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

/**
 * Answers the requests for one route of a redirect endpoint, without asking a data source whether
 * the resource exists. {@link EndpointRegistrar} creates and registers it.
 */
final class RedirectController {

  private final EndpointRoute route;
  private final UriTemplate location;

  RedirectController(EndpointRoute route, UriTemplate location) {
    this.route = route;
    this.location = location;
  }

  public ResponseEntity<Void> redirect(HttpServletRequest request)
      throws HttpRequestMethodNotSupportedException {
    EndpointRoute.Requested requested = route.read(request);
    URI base = route.tenant().base();
    String target = location.expand(base, requested.variables());
    if (target.startsWith("/")) {
      target = base + target;
    }
    String suffix = requested.format() == null ? "" : requested.format().suffix();
    // As text, because a URI object would refuse or rewrite some values that clients send.
    return ResponseEntity.status(HttpStatus.SEE_OTHER)
        .header(HttpHeaders.LOCATION, extend(target, suffix, request.getQueryString()))
        .build();
  }

  /** Adds a suffix to the path of a URL, and a query string to its query. */
  private static String extend(String url, String suffix, String query) {
    int fragmentStart = url.indexOf('#') < 0 ? url.length() : url.indexOf('#');
    String fragment = url.substring(fragmentStart);
    String rest = url.substring(0, fragmentStart);
    int pathEnd = rest.indexOf('?') < 0 ? rest.length() : rest.indexOf('?');
    String ownQuery = rest.substring(pathEnd);
    String added = query == null ? "" : (ownQuery.isEmpty() ? "?" : "&") + query;
    return rest.substring(0, pathEnd) + suffix + ownQuery + added + fragment;
  }
}
