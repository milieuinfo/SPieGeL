package be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem;

import java.net.URI;
import org.springframework.http.HttpStatus;

/** The kinds of error that SPieGeL answers with (ADR 0016). Their names are stable. */
public enum ProblemType {
  INVALID_REQUEST(HttpStatus.BAD_REQUEST, "invalid-request", "The request is not valid"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "not-found", "Not found"),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "method-not-allowed", "Method not allowed"),
  NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "not-acceptable", "Not acceptable"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal error"),
  SOURCE_ERROR(HttpStatus.BAD_GATEWAY, "source-error", "A data source failed"),
  SOURCE_TIMEOUT(
      HttpStatus.GATEWAY_TIMEOUT, "source-timeout", "A data source did not answer in time");

  private final HttpStatus status;
  private final URI uri;
  private final String title;

  ProblemType(HttpStatus status, String name, String title) {
    this.status = status;
    this.uri = URI.create("https://w3id.org/spiegel/problem/" + name);
    this.title = title;
  }

  /** The type for an error that Spring or Tomcat found, by its status. */
  static ProblemType of(int status) {
    for (ProblemType type : values()) {
      if (type.status.value() == status) {
        return type;
      }
    }
    return switch (status) {
      // Tomcat's answers to a transfer encoding or an HTTP version that it does not know
      case 501, 505 -> INVALID_REQUEST;
      default -> status >= 400 && status < 500 ? INVALID_REQUEST : INTERNAL_ERROR;
    };
  }

  HttpStatus status() {
    return status;
  }

  URI uri() {
    return uri;
  }

  String title() {
    return title;
  }
}
