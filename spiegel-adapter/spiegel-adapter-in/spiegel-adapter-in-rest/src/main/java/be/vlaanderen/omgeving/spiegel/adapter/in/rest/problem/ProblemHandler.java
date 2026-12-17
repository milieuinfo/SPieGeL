package be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.filter.RequestFilter;
import be.vlaanderen.omgeving.spiegel.model.exception.ResourceNotFoundException;
import be.vlaanderen.omgeving.spiegel.model.exception.SourceFailedException;
import be.vlaanderen.omgeving.spiegel.model.exception.SourceTimeoutException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns every exception into a problem (RFC 9457, ADR 0016). It sets the media type itself, so that
 * Spring does not negotiate the format of an error. The body says nothing of an exception, except
 * the detail of a {@link ProblemException}.
 */
@RestControllerAdvice
class ProblemHandler {

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handle(
      HttpRequestMethodNotSupportedException exception, HttpServletRequest request) {
    String[] allowed = exception.getSupportedMethods();
    return problem(ProblemType.METHOD_NOT_ALLOWED)
        .header(HttpHeaders.ALLOW, allowed == null ? "" : String.join(", ", allowed))
        .body(body(ProblemType.METHOD_NOT_ALLOWED, request));
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handle(ProblemException exception, HttpServletRequest request) {
    ProblemDetail body = body(exception.type(), request);
    body.setDetail(exception.getMessage());
    ResponseEntity.BodyBuilder response = problem(exception.type());
    return (exception.variesOnAccept() ? response.varyBy(HttpHeaders.ACCEPT) : response).body(body);
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handle(Exception exception, HttpServletRequest request) {
    ProblemType type =
        switch (exception) {
          case ResourceNotFoundException e -> ProblemType.NOT_FOUND;
          case SourceTimeoutException e -> ProblemType.SOURCE_TIMEOUT;
          case SourceFailedException e -> ProblemType.SOURCE_ERROR;
          case ErrorResponse response -> ProblemType.of(response.getStatusCode().value());
          default -> ProblemType.INTERNAL_ERROR;
        };
    if (type.status().is5xxServerError()) {
      RequestFilter.logFailure(request, exception);
    }
    return answer(type, request);
  }

  static ResponseEntity<ProblemDetail> answer(ProblemType type, HttpServletRequest request) {
    return problem(type).body(body(type, request));
  }

  private static ResponseEntity.BodyBuilder problem(ProblemType type) {
    ResponseEntity.BodyBuilder response =
        ResponseEntity.status(type.status()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
    return type.status().is5xxServerError()
        ? response.cacheControl(CacheControl.noStore())
        : response;
  }

  private static ProblemDetail body(ProblemType type, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatus(type.status());
    problem.setType(type.uri());
    problem.setTitle(type.title());
    problem.setInstance(URI.create(RequestFilter.identifier(request)));
    return problem;
  }
}
