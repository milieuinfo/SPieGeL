package be.vlaanderen.omgeving.spiegel;

import java.net.URI;
import java.net.URISyntaxException;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration in YAML, and its mapping to the domain model */
@ConfigurationProperties(prefix = "spiegel")
public class ApplicationProperties {

  public String baseUrl;
  public URI sparqlEndpointURI;

  public String getBaseUrl() {
    return baseUrl;
  }

  public ApplicationProperties setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
    return this;
  }

  public URI getSparqlEndpointURI() {
    return sparqlEndpointURI;
  }

  public ApplicationProperties setSparqlEndpointUrl(String sparqlEndpointUrl) {
    try {
      sparqlEndpointURI = new URI(sparqlEndpointUrl);
    } catch (URISyntaxException e) {
      throw new RuntimeException(e);
    }
    return this;
  }
}
