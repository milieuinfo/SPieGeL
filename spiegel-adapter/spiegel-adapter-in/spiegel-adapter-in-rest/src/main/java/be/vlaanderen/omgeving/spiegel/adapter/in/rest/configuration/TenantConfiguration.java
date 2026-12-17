package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

import java.net.URI;
import java.util.List;

/**
 * A tenant as the web adapter sees it.
 *
 * @param name the name of the tenant in the configuration
 * @param base the public address of the tenant, without a slash at the end; every URL in a response
 *     starts with it
 * @param match how to recognise a request for this tenant
 * @param endpoints the endpoints of the tenant
 */
public record TenantConfiguration(
    String name, URI base, TenantMatch match, List<EndpointConfiguration> endpoints) {

  public TenantConfiguration {
    endpoints = List.copyOf(endpoints);
  }
}
