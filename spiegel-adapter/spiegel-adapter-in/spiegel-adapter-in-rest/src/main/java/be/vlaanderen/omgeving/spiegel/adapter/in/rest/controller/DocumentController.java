package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration.Document;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.mapper.ResourceMapper;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import org.apache.jena.graph.Graph;
import org.apache.jena.riot.RDFFormat;
import org.apache.jena.riot.RDFWriter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Answers the requests for one route of a document endpoint with the description of a resource.
 * {@link EndpointRegistrar} creates and registers it.
 */
final class DocumentController {

  private static final MediaType TURTLE = MediaType.parseMediaType("text/turtle");

  private final EndpointRoute route;
  private final Document endpoint;
  private final GetResourceUseCase getResource;

  DocumentController(EndpointRoute route, Document endpoint, GetResourceUseCase getResource) {
    this.route = route;
    this.endpoint = endpoint;
    this.getResource = getResource;
  }

  public ResponseEntity<byte[]> describe(HttpServletRequest request)
      throws HttpRequestMethodNotSupportedException {
    EndpointRoute.Requested requested = route.read(request);
    // Turtle only, until step 4 of the plan of feature 001
    if (requested.format() != null && requested.format() != RdfFormat.TURTLE) {
      throw new ResponseStatusException(HttpStatus.NOT_ACCEPTABLE);
    }
    URI base = route.tenant().base();
    SpResource resource =
        ResourceMapper.toResource(
            endpoint.resource().expand(base, requested.variables()),
            base + requested.path(),
            requested.variables(),
            endpoint.key());
    Graph description =
        getResource.getResourceDescription(
            UserContext.ANONYMOUS, resource, new Profile(endpoint.defaultProfile()));
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    RDFWriter.source(description).format(RDFFormat.TURTLE_PRETTY).output(body);
    return ResponseEntity.ok().contentType(TURTLE).body(body.toByteArray());
  }
}
