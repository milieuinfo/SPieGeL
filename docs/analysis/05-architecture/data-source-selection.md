# Selecting the outbound adapter

**Date:** 2026-11-30
**Question:** [Adapter selection logic](../../specs/001-dereference-resource-as-rdf/adapter-selection-logic.md), feature 001
**Decision proposed in:** [ADR 0029](../../adr/0029-route-resources-to-repositories-outside-the-core.md)

*Note of 2026-12-17:* since [ADR 0031](../../adr/0031-configure-endpoints-by-kind.md), a tenant has endpoints instead of resource types with a pair of templates. Where this page says "tenant and URI template", read "endpoint". The comparison and the recommendation do not change: the endpoint's key is the route key that replaces `configid`.

## Question

Several outbound adapters can be configured at start-up, each implementing the same outbound port:

```java
public interface ResourceRepository {
  Optional<Graph> findByResource(UserContext userContext, SpResource spResource, Profile profile);
}
```

The combination of the tenant and the matching URI template decides which `ResourceRepository` describes a resource. How is that selection implemented so that:

1. the model and application modules stay independent of the concrete adapters and of Spring;
2. several adapter implementations are registered and initialised through Spring's dependency injection;
3. the adapter is selected at runtime, from the tenant and the URI template;
4. the selection is kept apart from data access;
5. everything can be tested in isolation and with Spring's application context?

## What is already fixed

- **Mostly one kind of adapter, with several instances.** A relational source such as PostgreSQL is reached through Ontop, which offers a SPARQL endpoint ([ADR 0009](../../adr/0009-ontop-for-relational-sources.md)). Fuseki and Virtuoso speak SPARQL too. A set such as "PostgreSQL, two Virtuoso stores and a Fuseki store" is therefore mostly **several instances of one kind of adapter** (`SparqlEndpointRepository` with a different endpoint and credentials), plus the occasional kind of its own, such as `VirtuosoResourceRepository`. The real question is how to build N instances from the YAML configuration and choose among them; which Java class each one is matters less.
- **The documents choose a data source per query.** Each query names its data source (FR-DS-01; [request flow](request-flow.md#steps), step 11), and AC-2.7 of [feature 001](../../specs/001-dereference-resource-as-rdf/spec.md) merges the results of two queries on two data sources into one description (deferred by ADR 0029). The SPARQL adapter selects, runs and merges the queries (steps 10 to 12).
- **Only the web adapter knows the tenant and the URI template.** The core knows no URI templates ([hexagonal design](hexagonal-design.md)), so the result of the match has to reach the outbound side through the `Resource` (`SpResource`). Today the candidates are `resourceType` (experimental) and `configid`, which its Javadoc calls a temporary hack.
- **Wiring today.** `ApplicationConfig` creates a single `ResourceRepository` bean and `GetResourceService` takes exactly one.
- **The configuration is bound by `spiegel-bootstrap`** and mapped to the adapters' own configuration types ([ADR 0028](../../adr/0028-tenant-configuration-in-yaml.md)). The number of data sources is known only from the YAML.

## Building the instances

Every approach below except C needs the same building block: **a factory per kind of adapter**, contributed by the adapter's module as a Spring bean.

```java
public interface ResourceRepositoryFactory {
  String kind();                                   // for example "sparql" or "virtuoso"
  ResourceRepository create(DataSourceConfiguration configuration);
}
```

`spiegel-bootstrap` receives every factory as a `List<ResourceRepositoryFactory>`, creates one instance per configured repository, and validates at start-up that every tenant and URI template refers to one of them by name. The instances are plain objects, not beans, because their number comes from the YAML. Where the factory interface lives (in an adapter module that the others share, or in bootstrap's own API) follows the [dependency rules](module-structure.md#dependency-rules).

## Approaches

### A. A routing composite behind the existing port

**How it works.** One `RoutingResourceRepository implements ResourceRepository` holds a `Map<String, ResourceRepository>`. It looks the target up with the route key in the `SpResource` and delegates to it. This is the pattern of Spring's `AbstractRoutingDataSource`.

```java
public final class RoutingResourceRepository implements ResourceRepository {
  private final Map<String, ResourceRepository> byRoute;

  @Override
  public Optional<Graph> findByResource(UserContext u, SpResource r, Profile p) {
    var target = byRoute.get(r.configid());
    if (target == null) {
      throw new IllegalStateException("No repository for route " + r.configid());
    }
    return target.findByResource(u, r, p);
  }
}
```

**Where the selection lives.** In `spiegel-bootstrap`, or in a small module of its own. The core does not change: `GetResourceService` still gets one `ResourceRepository`.

**Spring.** The factories above; bootstrap builds the map and exposes the composite as the only `ResourceRepository` bean.

**Advantages.** The core stays unaware that there is more than one source. An unknown route or data source stops start-up. The router is tested with lambdas as repositories.

**Disadvantages.** One more level of indirection. If one template needs several *kinds* of adapter, the composite has to merge, which is domain logic outside the core.

### B. A selector port in the core

**How it works.** The core gets a second outbound port that returns the repositories for a resource. `GetResourceService` asks it, calls them and merges the results itself.

```java
public interface ResourceRepositories {
  List<ResourceRepository> forResource(SpResource resource);
}
```

**Where the selection lives.** The policy (route to sources) in the implementation of that port, in bootstrap. Merging, concurrency, timeouts and the behaviour on failure in the core.

**Spring.** The same factories as in A; bootstrap provides the implementation of `ResourceRepositories`.

**Advantages.** Merging and "one failure fails all" (NFR-SEC-07) become explicit, testable domain rules. Mixing kinds of adapter for one template needs nothing extra.

**Disadvantages.** A port that returns ports is unusual. The core now knows that there are several sources, and the per-source pool and timeout (NFR-OPS-02) move into it.

### C. A strategy with `supports(...)`

**How it works.** Every repository gets `boolean supports(SpResource)`. Spring injects a `List<ResourceRepository>`, and a composite or the core takes the first that answers `true`.

**Spring.** Simple: list injection and `@Order`.

**Disadvantages.** The selection is spread over the adapters, which then need the routing configuration. That conflicts with requirement 4. Overlaps between adapters are not found at start-up; the order decides.

### D. A registry of named Spring beans

**How it works.** One bean per configured data source, collected by Spring as a `Map<String, ResourceRepository>` keyed by bean name; the configuration refers to those names.

**Disadvantages.** The number of beans comes from the YAML, so they must be registered programmatically, with a `BeanDefinitionRegistryPostProcessor`. That runs before the normal binding of `@ConfigurationProperties`, which makes it awkward. The configuration becomes coupled to bean names. Spring adds little over the map that A builds in one line.

### E. Routing in the web adapter

**How it works.** Bootstrap creates one `GetResourceService` per route, each with its own repository, and the controller chooses the use case from a `Map<String, GetResourceUseCase>`.

**Advantages.** The core stays trivial, and the choice is made where the route is known.

**Disadvantages.** The driving adapter then decides, indirectly, about driven adapters. Everything the core does per request (cache, merging, checks) exists once per route. Not recommended.

## Comparison

| | A. Routing composite | B. Selector port | C. `supports()` | D. Bean registry | E. In the web adapter |
|---|---|---|---|---|---|
| Hexagonal purity | high, core unchanged | high, core explicit | medium | medium | low |
| Selection apart from data access | yes | yes | no | yes | yes, in the wrong place |
| Unit testing | easy | easy | medium | hard | medium |
| Integration test with the Spring context | easy | easy | easy | hard | easy |
| Several sources for one template | in the composite (SPARQL: in the adapter) | in the core | hard | in the composite | per instance |
| Adding a kind of adapter | a factory bean | a factory bean | a bean with `supports` | a bean registration | a factory and wiring |
| Fails fast on a bad configuration | yes | yes | no | partly | yes |
| Complexity | low | medium | low | high | medium |

## Recommendation

1. **Build the instances with a factory per kind of adapter** and create them from the YAML in `spiegel-bootstrap`.
2. **Give the route a proper place in `SpResource`**: an opaque key that the web adapter fills in from the tenant and the URI template, and that the core passes on without interpreting it. It replaces `configid`.
3. **Route with a composite (A).** Each tenant and URI template refers by name to one of the configured repositories; several can refer to the same one. All queries of a template run on that repository, so merging several data sources into one description (AC-2.7) is deferred. Combining different *kinds* of adapter for one template is not supported until it is needed.
4. **Move to B** when one description must come from different kinds of adapter. Merging then belongs in the core.

The decision that shapes all of this is **whether a data source is chosen per URI template or per query**. [ADR 0029](../../adr/0029-route-resources-to-repositories-outside-the-core.md) proposes both: per template for the repository, per query for the data source within it.
