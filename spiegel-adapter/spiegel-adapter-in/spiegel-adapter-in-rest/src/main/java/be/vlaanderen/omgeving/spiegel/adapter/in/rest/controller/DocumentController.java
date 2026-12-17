package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration.Document;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.mapper.ResourceMapper;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemException;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemType;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.util.List;
import org.apache.jena.graph.Graph;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.shared.JenaException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.ServletWebRequest;

/**
 * Answers the requests for one route of a document endpoint with the description of a resource.
 * {@link EndpointRegistrar} creates and registers it.
 *
 * <p>It writes the description itself, before there is a response. A message converter would be
 * called after the format is chosen, and some descriptions cannot be written as RDF/XML (ADR 0030).
 */
final class DocumentController {

  private static final FormatNegotiation NEGOTIATION = new FormatNegotiation();

  private final EndpointRoute route;
  private final Document endpoint;
  private final GetResourceUseCase getResource;

  DocumentController(EndpointRoute route, Document endpoint, GetResourceUseCase getResource) {
    this.route = route;
    this.endpoint = endpoint;
    this.getResource = getResource;
  }

  public ResponseEntity<byte[]> describe(ServletWebRequest request)
      throws HttpRequestMethodNotSupportedException {
    EndpointRoute.Requested requested = route.read(request.getRequest());
    String parameter = FormatNegotiation.parameter(request);
    RdfFormat suffix = requested.format();
    if (suffix != null && parameter != null && !suffix.extension().equals(parameter)) {
      throw new ProblemException(
          ProblemType.INVALID_REQUEST, "The format suffix and _format disagree.");
    }
    // Before the data source is asked, because without an acceptable format there is no answer
    List<MediaType> acceptable =
        suffix != null ? List.of(suffix.mediaType()) : NEGOTIATION.resolveMediaTypes(request);
    boolean negotiated = suffix == null && parameter == null;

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

    for (MediaType mediaType : acceptable) {
      RdfFormat format = RdfFormat.of(mediaType);
      byte[] body = write(description, format);
      if (body != null) {
        return response(resource.documentUri(), format, negotiated).body(body);
      }
    }
    ProblemException problem =
        new ProblemException(
            ProblemType.NOT_ACCEPTABLE, "The description cannot be expressed in RDF/XML.");
    throw negotiated ? problem.varyingOnAccept() : problem;
  }

  /** The description in a format, or {@code null} if that format cannot express it. */
  private static byte[] write(Graph description, RdfFormat format) {
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    // For every value in JSON-LD, jakarta.json looks for its implementation with the class loader
    // of
    // the thread. In the executable jar that takes longer than all the rest. This class loader has
    // none, so that jakarta.json uses its default at once.
    Thread thread = Thread.currentThread();
    ClassLoader original = thread.getContextClassLoader();
    thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
    try {
      RDFWriter.source(description).format(format.writer()).output(body);
      return body.toByteArray();
    } catch (JenaException e) {
      if (format == RdfFormat.RDF_XML) {
        return null;
      }
      throw e;
    } finally {
      thread.setContextClassLoader(original);
    }
  }

  private static ResponseEntity.BodyBuilder response(
      String documentUri, RdfFormat format, boolean negotiated) {
    String fileName = documentUri.substring(documentUri.lastIndexOf('/') + 1) + format.suffix();
    ResponseEntity.BodyBuilder response =
        ResponseEntity.ok()
            .contentType(format.mediaType())
            // Without it, Spring adds one with the name f.txt to a URL that ends in .nt or .5
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.inline().filename(fileName).build().toString());
    for (RdfFormat alternate : RdfFormat.values()) {
      response.header(
          HttpHeaders.LINK,
          "<%s%s>; rel=\"alternate\"; type=\"%s\""
              .formatted(documentUri, alternate.suffix(), alternate.mediaType()));
    }
    if (negotiated) {
      response
          .varyBy(HttpHeaders.ACCEPT)
          .header(HttpHeaders.CONTENT_LOCATION, documentUri + format.suffix());
    }
    return response;
  }
}
