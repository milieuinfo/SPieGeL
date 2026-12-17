package be.vlaanderen.omgeving.spiegel.application.service;

import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import be.vlaanderen.omgeving.spiegel.model.exception.ResourceNotFoundException;
import java.util.Objects;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;

/**
 * Application service that implements {@link GetResourceUseCase}.
 *
 * <p>The description is what the {@link ResourceRepository} returns, whatever that holds (ADR
 * 0032). This service only adds the links between the resource and its document (FR-URI-07).
 */
public class GetResourceService implements GetResourceUseCase {

  private static final String FOAF = "http://xmlns.com/foaf/0.1/";
  private static final Node PRIMARY_TOPIC = NodeFactory.createURI(FOAF + "primaryTopic");
  private static final Node PAGE = NodeFactory.createURI(FOAF + "page");

  private final ResourceRepository resourceRepository;

  public GetResourceService(ResourceRepository resourceRepository) {
    this.resourceRepository = Objects.requireNonNull(resourceRepository, "resourceRepository");
  }

  @Override
  public Graph getResourceDescription(
      UserContext userContext, SpResource resource, Profile profile) {
    Graph description =
        resourceRepository
            .findByResource(userContext, resource, profile)
            .filter(found -> !found.isEmpty())
            .orElseThrow(() -> new ResourceNotFoundException(resource));
    if (!resource.uri().equals(resource.documentUri())) {
      Node thing = NodeFactory.createURI(resource.uri());
      Node document = NodeFactory.createURI(resource.documentUri());
      description.add(document, PRIMARY_TOPIC, thing);
      description.add(thing, PAGE, document);
    }
    return description;
  }
}
