package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.RestAdapterConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.mapper.RdfGraphToJenaMapper;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import org.apache.commons.rdf.api.Graph;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Driving (inbound) adapter that exposes the core's {@link GetResourceUseCase} over HTTP using
 * Spring MVC.
 *
 * <p>This controller is the HTTP entry point of the hexagon described in {@code
 * docs/hexagonal-architecture.md}: it translates an incoming HTTP request into the domain objects
 * the core understands ({@link UserContext}, {@link SpResource}, {@link Profile}), invokes the
 * {@link GetResourceUseCase} input port, and maps the resulting RDF {@link Graph} to a Jena {@link
 * Model} (via {@link RdfGraphToJenaMapper}) so it can be rendered as the representation requested
 * through content negotiation (the {@code Accept} header).
 *
 * <p>Besides plain dereferencing, this adapter is also expected to apply any configured {@code 303}
 * redirects before invoking the use case; see the package Javadoc for the full set of
 * responsibilities of this adapter (dereferencing, redirects, content negotiation and the {@code
 * /sparql} endpoint).
 *
 * <p><strong>Work in progress:</strong> request parsing (matching endpoint configuration, building
 * the {@link SpResource} and {@link Profile}, selecting redirects) and response rendering (the
 * content negotiation views) are not yet implemented; see the inline {@code todo} list on {@link
 * #get}.
 *
 * @see GetResourceUseCase
 * @see RdfGraphToJenaMapper
 */
@RestController
public class ResourceController {

  private final GetResourceUseCase getResourceUseCase;
  private final RestAdapterConfiguration restAdapterConfiguration;
  private final RdfGraphToJenaMapper rdfGraphToJenaMapper = new RdfGraphToJenaMapper();

  public ResourceController(
      GetResourceUseCase getResourceUseCase, RestAdapterConfiguration restAdapterConfiguration) {
    this.getResourceUseCase = getResourceUseCase;
    this.restAdapterConfiguration = restAdapterConfiguration;
  }

  @GetMapping(
      path = "/{*path}",
      produces = {"text/turtle", "application/rdf+xml"})
  public ResponseEntity<Model> get(
      @PathVariable("path") String path,
      HttpServletRequest request,
      HttpServletResponse response,
      @RequestHeader(value = HttpHeaders.ACCEPT, required = false, defaultValue = "")
          List<MediaType> acceptHeaders) {

    // todo translation to a UserContext object and the Profile object.
    // dummy implementation for now.
    UserContext userContext = new UserContext("dummy", Collections.singleton("dummy"));
    Profile profile = new Profile("dummy");

    // todo translation to a SpResource object.
    // dummy implementation for now.
    PathSegments pathSegments = splitLastSegment(path);
    String parentPath = pathSegments.parentPath();
    String lastSegment = pathSegments.lastSegment();
    SpResource spResource =
        new SpResource(
            restAdapterConfiguration.tenants().getFirst().base().toString(),
            parentPath,
            lastSegment,
            "dummy",
            Collections.emptyMap(),
            "dummy");

    // call inbound port to get the resource description
    Model model = getResource(userContext, spResource, profile);

    // send requested representation based on content negotiation
    HttpHeaders responseHeaders = new HttpHeaders();
    //    return ResponseEntity.ok()
    //        .headers(responseHeaders)
    //        .contentType(MediaType.parseMediaType("text/turtle"))
    //        .body(utf8Resource(writeModel(model, Lang.TURTLE)));
    return ResponseEntity.ok().headers(responseHeaders).body(model);

    // todo
    // 0. Before this controller method is entered some http servlet filters will be executed (i.e
    // authentication, rate limit, etc) which will be result
    // in objects available in the request scope or in a direct response (i.e rate limit).
    // Which filters is still to decide but will probably result in a UserContext object being
    // available in the request scope and a hostname (tenant)
    // 1. Create or get UserContext.
    // 2. Get matching redirect endpoints (defined in the configuration) based on incoming request
    // and the configuration
    //   - this are endpoints configurations that the application must do a redirect.
    // 2.1 if match perform the redirect on the best matched redirect configuration (most selective)
    // 2.2 else (no redirect endpoint) get all matching document endpoint path definitions
    // 3. select the best match (most selective).
    // 5. Determine and create SpResource object based on incoming request and selected document
    // endpoint path definition
    // 5, Determine and create Profile object based on incoming request, selected document endpoint
    // path definition, a specific query parameter or header of incoming request
    // 6. Call getResourceUseCase
    // 7. Map retrieved description of the resource to jena model (the structured data)
    // 8. Render the appropriate view (representation) based on content negotiation and profile (in
    // this step the profile only determines the representation,
    // 8.1 make use of the spring content negotiation mechanism, custom http message converters,
    // thymeleaf in case of html, etc...
  }

  private Model getResource(UserContext userContext, SpResource spResource, Profile profile) {
    Graph resourceDescription =
        getResourceUseCase.getResourceDescription(userContext, spResource, profile);
    return rdfGraphToJenaMapper.toJenaModel(resourceDescription);
  }

  private PathSegments splitLastSegment(String path) {
    String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    int lastSlash = trimmed.lastIndexOf('/');
    if (lastSlash < 0) {
      return new PathSegments("", trimmed);
    }
    return new PathSegments(trimmed.substring(0, lastSlash), trimmed.substring(lastSlash + 1));
  }

  private record PathSegments(String parentPath, String lastSegment) {}

  private String toUri(SpResource spResource) {
    return spResource.namespace() + "/" + spResource.pad() + "/" + spResource.localid();
  }

  private static Resource utf8Resource(String s) {
    return new ByteArrayResource(s.getBytes(StandardCharsets.UTF_8));
  }

  private static String writeModel(Model model, Lang lang) {
    StringWriter sw = new StringWriter();
    RDFDataMgr.write(sw, model, lang);
    return sw.toString();
  }
}
