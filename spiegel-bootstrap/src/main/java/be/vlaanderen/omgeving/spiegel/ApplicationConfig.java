package be.vlaanderen.omgeving.spiegel;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.RestAdapterConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.repository.SparqlEndpointRepository;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.service.QueryCatalog;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.application.service.GetResourceService;
import be.vlaanderen.omgeving.spiegel.model.Profile;
import be.vlaanderen.omgeving.spiegel.model.SpResource;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Configures, instantiates, and wires the (framework-free) application services, in- and outbound
 * adapters into the Spring context.
 */
@Configuration
@ComponentScan(basePackages = {"be.vlaanderen.omgeving.spiegel"})
public class ApplicationConfig {

  /** Spring Boot finds this validator by the name of the bean. */
  @Bean(EnableConfigurationProperties.VALIDATOR_BEAN_NAME)
  static ConfigurationValidator configurationValidator() {
    return new ConfigurationValidator();
  }

  @Bean
  ConfigurationMapper.Result adapterConfiguration(SpiegelProperties properties) {
    return ConfigurationMapper.map(properties);
  }

  @Bean
  RestAdapterConfiguration restAdapterConfiguration(ConfigurationMapper.Result configuration) {
    return configuration.rest();
  }

  @Bean
  GetResourceUseCase getResourceUseCase(ResourceRepository resourceRepository) {
    return new GetResourceService(resourceRepository);
  }

  @Bean
  ResourceRepository resourceRepository(ConfigurationMapper.Result configuration) {
    return new SparqlEndpointRepository(
        configuration.dataSources().getFirst().url(), null, dummyQueryCatalog());
  }

  private QueryCatalog dummyQueryCatalog() {
    return new QueryCatalog() {
      @Override
      public List<String> lookupQueries(SpResource resource, Profile profile) {
        return List.of(PROPEERTIES, OUTGOING_RELATIONS, INCOMING_RELATIONS);
      }
    };
  }

  private static final String INCOMING_RELATIONS =
      """
           PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
           PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
           PREFIX skos: <http://www.w3.org/2004/02/skos/core#>

           CONSTRUCT {
                 ?s ?p ?resource.
                 ?s rdfs:label ?lbl.
                 ?s skos:prefLabel ?slbl.
                 ?p rdfs:label ?plbl.
                 ?p skos:prefLabel ?pslbl.
           }
           WHERE {
              ?s ?p ?resource.
              OPTIONAL {?s rdfs:label ?lbl.}
              OPTIONAL {?s skos:prefLabel ?slbl.}
              OPTIONAL {?p rdfs:label ?plbl.}
              OPTIONAL {?p skos:prefLabel ?pslbl.}
           }
           """;

  private static final String OUTGOING_RELATIONS =
      """
            PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
            PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
            PREFIX skos: <http://www.w3.org/2004/02/skos/core#>

            CONSTRUCT {
            	?resource ?p ?o.
            	?p rdfs:label ?plbl.
            	?p skos:prefLabel ?pslbl.
            	?p rdf:type ?ptype.

            	?o rdfs:label ?olbl.
            	?o skos:prefLabel ?oslbl.

            }
            WHERE {
            	  ?resource ?p ?o.
            	  FILTER (isURI(?o))

            	  OPTIONAL {?p rdfs:label ?plbl.}
            	  OPTIONAL {?p skos:prefLabel ?pslbl.}
            	  OPTIONAL {?p rdf:type ?ptype.}

            	  OPTIONAL {?o rdfs:label ?olbl.}
            	  OPTIONAL {?o skos:prefLabel ?oslbl.}
            }
            """;
  private static final String PROPEERTIES =
      """

            PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
            PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
            PREFIX skos: <http://www.w3.org/2004/02/skos/core#>

            CONSTRUCT {
                ?resource ?p ?v.

                ?p rdfs:label ?plbl.
                ?p skos:prefLabel ?pslbl.
                ?p rdf:type ?ptype.
            }
            WHERE {
                ?resource ?p ?v.
                FILTER (isLiteral(?v))

                OPTIONAL {?p rdfs:label ?plbl.}
                OPTIONAL {?p skos:prefLabel ?pslbl.}
                OPTIONAL {?p rdf:type ?ptype.}
            }
            """;
}
