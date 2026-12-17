package be.vlaanderen.omgeving.spiegel;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.RestAdapterConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration.SparqlEndpointConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.repository.SparqlEndpointRepository;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import be.vlaanderen.omgeving.spiegel.application.port.out.ResourceRepository;
import be.vlaanderen.omgeving.spiegel.application.service.GetResourceService;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;

/**
 * Configures, instantiates, and wires the (framework-free) application services, in- and outbound
 * adapters into the Spring context.
 */
@Configuration
@ComponentScan(basePackages = {"be.vlaanderen.omgeving.spiegel"})
public class ApplicationConfig {

  /** Spring Boot finds this validator by the name of the bean. */
  @Bean(EnableConfigurationProperties.VALIDATOR_BEAN_NAME)
  @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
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

  /** One repository per data source, behind the one that finds it for a resource. */
  @Bean
  ResourceRepository resourceRepository(ConfigurationMapper.Result configuration) {
    Map<String, ResourceRepository> byEndpoint = new HashMap<>();
    for (SparqlEndpointConfiguration dataSource : configuration.dataSources()) {
      ResourceRepository repository = new SparqlEndpointRepository(dataSource);
      dataSource.queries().keySet().forEach(endpoint -> byEndpoint.put(endpoint, repository));
    }
    return new RoutingResourceRepository(byEndpoint);
  }
}
