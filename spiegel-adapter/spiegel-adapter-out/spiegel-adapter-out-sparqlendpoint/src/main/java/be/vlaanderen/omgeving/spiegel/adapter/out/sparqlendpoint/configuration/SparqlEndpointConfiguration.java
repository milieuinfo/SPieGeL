package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * A SPARQL endpoint to read from, with the queries that run on it.
 *
 * @param name the name of the data source in the configuration
 * @param url the address for SPARQL 1.1 Protocol queries
 * @param timeout how long to wait for the answer to one query
 * @param queries the queries of each endpoint that reads from this data source, by endpoint key
 */
public record SparqlEndpointConfiguration(
    String name, URI url, Duration timeout, Map<String, DescriptionQueries> queries) {

  public SparqlEndpointConfiguration {
    queries = Map.copyOf(queries);
  }
}
