# 0029. Route each resource to one repository by tenant and URI template, outside the core

- **Status:** Accepted
- **Date:** 2026-11-30

## Context

Several outbound adapters can be configured at start-up, all implementing the same outbound port, `ResourceRepository`. The combination of the tenant and the matching URI template decides which one describes a resource ([adapter selection logic](../specs/001-dereference-resource-as-rdf/adapter-selection-logic.md)). The approaches are compared in [Selecting the outbound adapter](../analysis/05-architecture/data-source-selection.md).

Forces:

- The model and application modules depend on no adapter and on no Spring ([module structure](../analysis/05-architecture/module-structure.md#dependency-rules)).
- Only the web adapter knows the tenant and the URI template. The core knows no URI templates.
- Most sources speak SPARQL, relational ones through Ontop ([ADR 0009](0009-ontop-for-relational-sources.md)). The adapters are therefore mostly several instances of one kind, which differ by endpoint and credentials.
- Each query names its own data source (FR-DS-01), and one description may merge queries on two data sources (AC-2.7 of feature 001). The SPARQL adapter selects, runs and merges the queries ([request flow](../analysis/05-architecture/request-flow.md#steps), steps 10 to 12).
- The number of data sources is known only from the YAML configuration ([ADR 0028](0028-tenant-configuration-in-yaml.md)).
- Today `SpResource` carries an experimental `configid`, described as a temporary hack, and `GetResourceService` takes exactly one `ResourceRepository`.

## Decision

1. **The route is part of the `Resource`.** `SpResource` gets an opaque route key, which the web adapter fills in from the tenant and the URI template it matched (request flow, step 2). The core passes it on and does not interpret it. It replaces `configid`.
2. **Each kind of outbound adapter contributes a factory** as a Spring bean, which creates a `ResourceRepository` from that adapter's own configuration type. The YAML declares the repositories by name, each with its kind and its configuration, and `spiegel-bootstrap` creates one instance per configured repository. The instances are plain objects, not Spring beans. The configuration of a tenant and URI template refers to one of them by name; several templates and tenants can refer to the same one.
3. **One routing `ResourceRepository` selects the instance** that the tenant and URI template refer to, by the route key, and is the only `ResourceRepository` bean. It lives in `spiegel-bootstrap`. The core is not changed by the selection: `GetResourceService` keeps one `ResourceRepository`.
4. **One route leads to exactly one repository.** All queries of a URI template run on the repository it refers to. Merging the results of several data sources into one description (AC-2.7 of feature 001) is deferred.
5. **The routing is validated at start-up.** A URI template that refers to no repository, or to one that is not configured, stops start-up.

## Consequences

- The core and its tests do not change. The router is tested on its own with lambdas as repositories, and the wiring with Spring's application context.
- A new kind of adapter is a new module with a factory bean; the router and the core do not change.
- No beans have to be registered dynamically, and the configuration does not refer to bean names.
- AC-2.7 of feature 001 is deferred. When a description must merge several data sources, either one repository spans them, or the core merges the results of several repositories (approach B of the analysis).
- A description that combines different *kinds* of adapter, for example a SPARQL source and a search index, is not possible. When it is needed, a selector port in the core replaces the router, and merging moves into the core (approach B of the analysis). That needs a new ADR.
- `SpResource` changes: the route key replaces `configid`. The web adapter must always fill it in.

*Amended on 2026-12-17:* the route is the tenant's *endpoint* ([ADR 0031](0031-configure-endpoints-by-kind.md)), which takes the place of the URI template in this decision. The route key is the opaque endpoint key in the `Resource` (ADR 0031, decision 11). The repositories are the data sources under `spiegel.data-sources`, to which endpoints refer by name. With this amendment the decision is accepted.
