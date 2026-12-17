package be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.filter.RequestFilter;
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
 * Spring does not negotiate the format of an error. The body says nothing of the exception.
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
  ResponseEntity<ProblemDetail> handle(Exception exception, HttpServletRequest request) {
    ProblemType type =
        exception instanceof ErrorResponse response
            ? ProblemType.of(response.getStatusCode().value())
            : ProblemType.INTERNAL_ERROR;
    if (type == ProblemType.INTERNAL_ERROR) {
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
