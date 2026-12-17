package be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answers errors outside Spring MVC, such as one in a filter. It takes the place of Spring Boot's
 * error page.
 */
@RestController
class ProblemErrorController implements ErrorController {

  @RequestMapping("${spring.web.error.path:/error}")
  ResponseEntity<ProblemDetail> answer(HttpServletRequest request, HttpServletResponse response) {
    // Without a status, a client asked for this path itself.
    Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    ProblemType type =
        status instanceof Integer code ? ProblemType.of(code) : ProblemType.NOT_FOUND;
    if (type == ProblemType.METHOD_NOT_ALLOWED) {
      // Tomcat refuses TRACE itself, and then names every method that a servlet can have.
      response.setHeader(HttpHeaders.ALLOW, "GET, HEAD");
    }
    return ProblemHandler.answer(type, request);
  }
}
