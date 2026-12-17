package be.vlaanderen.omgeving.spiegel.adapter.out.virtuoso.repository;

import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import be.vlaanderen.omgeving.spiegel.model.UserContext;
import java.util.Optional;
import org.apache.jena.graph.Graph;

/**
 * Reads resources from Virtuoso This class might extend the SparqlEndpointRepository or use the
 * jdbs support of Virtuoso.
 */
public class VirtuosoResourceRepository implements ResourceRepository {

  @Override
  public Optional<Graph> findByResource(
      UserContext userContext, SpResource spResource, Profile profile) {
    return Optional.empty();
  }
}
