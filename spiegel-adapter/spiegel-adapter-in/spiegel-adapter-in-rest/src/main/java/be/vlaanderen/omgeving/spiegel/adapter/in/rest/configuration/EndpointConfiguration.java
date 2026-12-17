package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

/** An endpoint of a tenant. Each kind of endpoint has its own configuration (ADR 0031). */
public sealed interface EndpointConfiguration {

  /** Identifies the endpoint among those of all tenants. It has no meaning outside the adapters. */
  String key();

  /** The paths that the endpoint answers, without the tenant's path prefix. */
  PathTemplate path();

  /**
   * Redirects to another URL.
   *
   * @param location where to: a path on the tenant's public address, or an absolute URL
   */
  record Redirect(String key, PathTemplate path, UriTemplate location)
      implements EndpointConfiguration {}

  /**
   * Describes a resource.
   *
   * @param resource the URI of the resource that a path describes
   * @param defaultProfile the profile for a request that asks for none
   */
  record Document(String key, PathTemplate path, UriTemplate resource, String defaultProfile)
      implements EndpointConfiguration {}
}
