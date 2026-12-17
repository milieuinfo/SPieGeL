package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

import java.util.List;

/**
 * What the web adapter needs to know: the tenants, and the endpoints of each.
 *
 * @param tenants the tenants that this instance serves; at least one
 */
public record RestAdapterConfiguration(List<TenantConfiguration> tenants) {

  public RestAdapterConfiguration {
    tenants = List.copyOf(tenants);
  }
}
