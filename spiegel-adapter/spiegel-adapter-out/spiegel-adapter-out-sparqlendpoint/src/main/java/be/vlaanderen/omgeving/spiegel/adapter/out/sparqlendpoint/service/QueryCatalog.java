package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.service;

import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;

import java.util.List;

/**
 *
 */
public interface QueryCatalog {
    // todo does this method return the templates or the already resolved templates for the given resource and profile?
    List<String> lookupQueries(SpResource resource, Profile profile);
}
