# Hexagonal design

SPieGeL uses a hexagonal architecture (ports and adapters). The domain core holds the rules of a request that depend neither on HTTP nor on SPARQL, in a domain model of its own. The predecessor spreads such rules over scripts, templates and an XML catalogue. Which endpoint a request matches belongs to the web adapter, and which queries describe a resource belongs to the SPARQL adapter. The core depends only on interfaces (ports). Everything technology-specific lives in adapters.

!!! note "Status"
    This is the design as proposed by the analysis. Choices that need a formal decision will be recorded as [ADRs](../../adr/README.md).

## Context

SPieGeL reads RDF from data sources, which are SPARQL endpoints (FR-DS-01). Whether it may also read a file such as HDT in-process is [open question 29](../06-open-questions.md#architecture-and-operations). A triple store holds RDF that is loaded into it, including RDF that the loading chain has materialised from non-RDF sources with RML. A relational source that must be current is translated per request by Ontop, which offers its own SPARQL endpoint, so SPieGeL reads it like a store ([ADR 0009](../../adr/0009-ontop-for-relational-sources.md)).

```mermaid
flowchart LR
    CL[Clients and browsers] --> PX[Reverse proxy] --> S[SPieGeL]
    S -->|SPARQL| TS[(Triple store)]
    S -->|SPARQL| OT[Ontop endpoint]
    OT -->|R2RML, SQL per query| RDB[(PostgreSQL, Trino)]
    S -->|SPARQL| CX[(Cross-domain index, if any)]
    S --> IDP[OIDC provider]
    S -.->|Link rel=collection| LDES[LDES server]
    subgraph cfg [Configuration, outside SPieGeL]
        REPO[Configuration repository] -->|CI with spiegel-tools| ART[Configuration artefact: YAML]
    end
    ART --> S
    subgraph lc [Loading chain, outside SPieGeL]
        SRC[CSV, JSON, XML, Web APIs, periodic relational extracts] --> RML[RML processor]
    end
    RML -->|materialised RDF| TS
    RML -->|labels, search terms| CX
```

The portal and its federated SPARQL editor are pages of the umbrella domain's tenant, not separate services; the editor's queries run in the visitor's browser ([ADR 0025](../../adr/0025-federated-query-in-the-portal.md)). An index of data from several domains, such as labels or search terms, is never held by SPieGeL: it is a store of its own, filled by the loading chain, and read like any data source. Tools for writing and checking configuration are a separate artefact, `spiegel-tools` ([ADR 0026](../../adr/0026-system-boundary.md)).

## Ports and adapters

```mermaid
flowchart LR
    subgraph inbound [Inbound adapter: web, Spring MVC]
        WEB[Endpoints: document, redirect, page, static]
        SPQ[Endpoints: sparql]
        SRCH[HTTP: /keywordsearch]
        TPL[Routing: request → tenant, endpoint and Resource]
        AUTH[Authentication: token → UserContext]
        NEG[Negotiation: media type and profile]
        REN[Rendering: RDF formats, HTML]
    end
    subgraph core [Domain core]
        UC1([GetResourceUseCase])
        UC2([RunSparqlQuery: guarded pass-through])
        UC3([Search])
        M[Resource · UserContext · Profile · RDF description · AccessLevel]
    end
    subgraph outbound [Outbound adapters]
        CACHE[Cache]
        DS[(SPARQL data source: queries per endpoint and profile, triple store or Ontop)]
        SI[Search: the store's full-text index]
    end
    BOOT[spiegel-bootstrap: tenant configuration in YAML, wiring] -.-> inbound
    BOOT -.-> core
    BOOT -.-> outbound
    WEB --> UC1
    SPQ --> UC2
    SRCH --> UC3
    UC1 --> CACHE
    UC1 --> DS
    UC2 --> DS
    UC3 --> SI
```

Solid arrows are calls into or from a use case. The ports, in both directions, speak the core's own [domain model](#domain-model).

**The web adapter turns a request into the domain model.** `spiegel-adapter-in-rest` is implemented with Spring MVC. Before it calls a use case, it:

1. finds the tenant, by host name or by an internal path prefix, and then the endpoint among that tenant's endpoints. Endpoints are registered as Spring MVC routes at start-up, with one controller class per kind ([ADR 0031](../../adr/0031-configure-endpoints-by-kind.md));
2. handles a redirect endpoint itself;
3. creates a `Resource` for a document endpoint: it fills in the endpoint's template for the resource's URI and splits the result into `namespace`, `pad` and `localid`;
4. creates a `UserContext` with Spring Security, from the caller's token (phase 2);
5. negotiates the media type and the profile, from a query parameter and/or a header.

It then calls the use case with the `Resource`, the `Profile` and the `UserContext`, and renders the RDF description that comes back in the negotiated media type, with Jena RIOT for RDF formats and a template engine for HTML. Authentication and rendering are not ports of the core and not adapters of their own: they are part of the web adapter. The core knows no URI templates, no HTTP and no formats.

**The SPARQL adapter knows the queries.** For a `Resource` and a `Profile`, `spiegel-adapter-out-virtuoso` looks up in its configuration which queries the endpoint uses to describe that resource, binds the resource IRI into them, runs them on the configured data source and returns one RDF description. The core does not know the queries. They are query templates: trusted configuration, not checked against the query policy.

**An adapter checks callers' queries.** A query that arrives on `/sparql` is checked against the query policy (the allowed query forms, and no `SERVICE`) by an adapter, before it reaches a store. The core has no part in it. Whether the web adapter or the SPARQL adapter does it is decided when `/sparql` is built ([ADR 0011](../../adr/0011-query-policy.md)).

**The tenant configuration is not an adapter.** `spiegel-bootstrap` binds it from YAML with Spring (`@ConfigurationProperties`) and gives each module the part it needs when it wires the application (the dotted arrows): the web adapter gets the tenants, their endpoints and profiles, and the SPARQL adapter gets the data sources and the queries per endpoint and profile. Each adapter defines the configuration types it needs, because adapters do not depend on `spiegel-bootstrap`. The core neither reads the configuration nor calls a port for it ([ADR 0028](../../adr/0028-tenant-configuration-in-yaml.md)).

The order in which these parts act on a request is described in [Request flow](request-flow.md).

## Domain model

The core has a domain model of its own: a set of Java classes used by the inbound ports (the use cases that adapters call) and by the outbound ports (the interfaces that adapters implement). It includes at least:

| Concept | Responsibility |
|---|---|
| `Resource` | A structured identifier of the resource that a document endpoint describes (`SpResource`): `namespace`, `pad` and `localid`, which together are the resource's URI, whatever the URI policy. It also holds the URI of the document that describes the resource; whether the document's fragments are included; the values of the template's variables; and an opaque key of the endpoint, which the core passes on and an outbound adapter uses to find its configuration ([ADR 0031](../../adr/0031-configure-endpoints-by-kind.md), decision 11). |
| `UserContext` | The username and the roles of an authenticated caller, created by the web adapter with Spring Security. Empty for an unauthenticated caller, who has the *public* level. |
| `Profile` | A named view of a resource (for example *summary* or *full*), negotiated per Content Negotiation by Profile. The endpoint's default profile when the client asks for none. |
| RDF description | The merged RDF result, independent of format, as Jena's `org.apache.jena.graph.Graph` ([ADR 0010](../../adr/0010-jena-graph-types-in-the-core.md)). It holds what the configured queries return; the core leaves nothing out, and adds only the links between the document and the resource ([ADR 0032](../../adr/0032-configured-queries-define-a-description.md)). |
| `AccessLevel` | An ordered type (*public* < *internal* < *confidential* < *secret* < *top secret*). The caller's level is the highest level among their roles. Whether the core derives it from the `UserContext`, or only an outbound adapter needs it and maps the roles itself, is [open question 44](../06-open-questions.md#architecture-and-operations). |

Tenants, endpoints, URI templates, data sources and queries are not part of the domain model. They are configuration of the adapters that use them, bound by `spiegel-bootstrap` ([ADR 0028](../../adr/0028-tenant-configuration-in-yaml.md)).

Use cases (inbound ports):

- **`GetResourceUseCase`**: given a `Resource`, a `Profile` and a `UserContext`, return the RDF description, a redirect for a moved resource (`301`), a tombstone (`410`), or "not found".
- **`RunSparqlQuery`**: run a read-only query on behalf of a `UserContext`, on the one data source that the SPARQL endpoint names. This is a guarded pass-through rather than domain logic: the core does not interpret the query, and applies the bounded pool, the timeout and the result limit.
- **`Search`**: keyword search for a tenant on behalf of a `UserContext`.

Outbound ports:

| Port | Adapters |
|---|---|
| `ResourceRepository` | Describes a `Resource` for a `Profile` and a caller: SPARQL over HTTP (Jena), for triple stores and for Ontop endpoints over relational sources ([ADR 0009](../../adr/0009-ontop-for-relational-sources.md)). The adapter chooses the queries from its configuration and runs them with the credentials for the caller's level |
| `SearchPort` | The data source's own full-text index through SPARQL, such as `bif:contains` or `ql:contains-word` (FR-SRCH-01) |
| `CachePort` | In-memory; later a shared cache. The key is built from the `Resource`, the `Profile` and the caller's level (NFR-SEC-03); how the level is known follows open question 44 |
| `RateLimitPort` | In memory per node, each counting up to its share of the limit; later a shared store, falling back to the count per node when it fails ([ADR 0022](../../adr/0022-edge-concerns.md)) |

## Mapping from the predecessor

| Predecessor concept | SPieGeL equivalent | Note |
|---|---|---|
| Java accessor | Adapter (inbound or outbound) | Usually a direct translation |
| Scripts for `/doc`, `/ns`, `/sparql` and search | Use cases in the core | Currently mix caching, security and domain logic; to be separated |
| Routes generated at runtime per domain | Endpoints configured per tenant, registered as Spring MVC routes by the web adapter | No per-domain code |
| XML query catalogue and query templates | Queries per endpoint and profile, in the configuration of the SPARQL adapter | The most hidden business logic of the predecessor. Now configured and tested |
| RDF serialisation | Web adapter (`spiegel-adapter-in-rest`, Jena RIOT) | — |
| XSLT HTML rendering | Web adapter (`spiegel-adapter-in-rest`) | Template engine to be decided |
| File-based second-level cache | `CachePort` | The key includes the access level and profile (NFR-SEC-03) |
| OIDC flow scripts | Spring Security OAuth2 resource server / client in the web adapter, producing a `UserContext` | Large simplification |
| Environment variables → configuration | `@ConfigurationProperties` in `spiegel-bootstrap`, for the application and for the tenant configuration in YAML | [ADR 0028](../../adr/0028-tenant-configuration-in-yaml.md) |
| Concurrency throttle | Bounded executor or bulkhead per data source | NFR-OPS-02 |

## Rules that keep the core clean

- The core has **no** dependency on Spring, servlet APIs, Jena's HTTP client or any template engine. Its RDF type is Jena's `Graph`, from `jena-core` ([ADR 0010](../../adr/0010-jena-graph-types-in-the-core.md)); the core uses nothing from `jena-arq`: it neither parses nor runs SPARQL, nor reads or writes RDF formats.
- The core knows no URI templates and no queries. They belong to the web adapter and the SPARQL adapter.
- Adapters depend on the core; the core never depends on adapters.
- Authorisation is part of the use case, not of a filter that can be bypassed by a cache hit (NFR-SEC-03).
