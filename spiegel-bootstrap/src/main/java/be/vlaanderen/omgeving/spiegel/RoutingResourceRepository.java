package be.vlaanderen.omgeving.spiegel;

import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.graph.Graph;

/**
 * Passes each resource on to the repository of the data source that its endpoint uses (ADR 0029).
 *
 * @param byEndpoint the repositories by the key of the endpoint
 */
record RoutingResourceRepository(Map<String, ResourceRepository> byEndpoint)
    implements ResourceRepository {

  RoutingResourceRepository {
    byEndpoint = Map.copyOf(byEndpoint);
  }

  @Override
  public Optional<Graph> findByResource(
      UserContext userContext, SpResource resource, Profile profile) {
    return byEndpoint.get(resource.endpoint()).findByResource(userContext, resource, profile);
  }
}
