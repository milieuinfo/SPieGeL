package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.service;

import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;

import java.util.List;

/**
 *
 */
public class SparqlQueryCatalogService implements QueryCatalog {

    @Override
    public List<String> lookupQueries(SpResource resource, Profile profile) {
        return List.of();
    }
}
