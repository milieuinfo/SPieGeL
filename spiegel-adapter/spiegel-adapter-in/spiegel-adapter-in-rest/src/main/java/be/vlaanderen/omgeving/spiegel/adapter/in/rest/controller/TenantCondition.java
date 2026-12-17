package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantMatch;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.web.servlet.mvc.condition.RequestCondition;

/**
 * Limits a route to the requests for one tenant. The tenant is found first, then the endpoint (ADR
 * 0031, decision 6): when several tenants match a request, only the routes of the first one do.
 *
 * @param tenant the name of the tenant
 * @param tenants all tenants, the most specific first
 */
record TenantCondition(String tenant, List<TenantConfiguration> tenants)
    implements RequestCondition<TenantCondition> {

  /** The longest path prefix first, and then a rule with a host name before one without. */
  private static final Comparator<TenantConfiguration> MOST_SPECIFIC_FIRST =
      Comparator.<TenantConfiguration>comparingInt(t -> -t.match().pathPrefix().length())
          .thenComparing(t -> t.match().host() == null);

  TenantCondition {
    tenants = tenants.stream().sorted(MOST_SPECIFIC_FIRST).toList();
  }

  @Override
  public TenantCondition getMatchingCondition(HttpServletRequest request) {
    return tenants.stream()
        .filter(candidate -> matches(candidate.match(), request))
        .findFirst()
        .filter(found -> found.name().equals(tenant))
        .map(found -> this)
        .orElse(null);
  }

  private static boolean matches(TenantMatch match, HttpServletRequest request) {
    return (match.host() == null
            || match.host().equals(request.getServerName().toLowerCase(Locale.ROOT)))
        && (match.pathPrefix().isEmpty()
            || request.getRequestURI().startsWith(match.pathPrefix() + "/"));
  }

  @Override
  public TenantCondition combine(TenantCondition other) {
    return other;
  }

  /** Routes that match the same request are of the same tenant, so this does not order them. */
  @Override
  public int compareTo(TenantCondition other, HttpServletRequest request) {
    return 0;
  }
}
