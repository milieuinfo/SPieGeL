package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

/**
 * The rule by which a request is recognised as one for a tenant (ADR 0031, decision 6). When both
 * parts are set, both must hold.
 *
 * @param host the host name of the request, or {@code null} for any host name
 * @param pathPrefix the internal path to which the proxy forwards, such as {@code /imjv}, or an
 *     empty string for none
 */
public record TenantMatch(String host, String pathPrefix) {

  /** Matches every request: the rule of a tenant that is alone in a deployment. */
  public static final TenantMatch EVERYTHING = new TenantMatch(null, "");

  public TenantMatch {
    pathPrefix = pathPrefix == null ? "" : pathPrefix;
  }
}
