# Scope

## In scope

SPieGeL is a **read-only Linked Data publishing server**. It:

- dereferences URIs according to a configured URI policy: by default `id` / `doc` / `ns`, but any pattern, including hash URIs, Skolem IRIs and ELI paths;
- assembles the description of a resource from one or more queries on a configured data source; combining several sources in one description comes later ([ADR 0029](../../adr/0029-route-resources-to-repositories-outside-the-core.md));
- serialises that description in the representation the client negotiates (HTML, Turtle, RDF/XML, N-Triples, JSON-LD, RDF/JSON), optionally per profile;
- exposes one or more public, read-only SPARQL endpoints;
- serves home and portal pages and static content, such as JSON-LD contexts;
- serves several data domains (tenants), from one stateless deployment or one per domain ([open question 1](../06-open-questions.md#product-and-scope));
- enforces access levels on non-public data;
- offers a portal over its domains, as a page of the umbrella domain's tenant;
- ships command-line tools for writing and checking configuration (`spiegel-tools`).

## Out of scope

- **Writing data.** SPieGeL never modifies a data source. Loading and transforming data (ETL) is a separate concern.
- **Managing vocabularies.** Ontologies, concept schemes, SHACL shapes and catalogues are maintained elsewhere and loaded into the data sources. SPieGeL publishes them.
- **Serving event streams.** Linked Data Event Streams publish the same resources and are served by an LDES server, such as OpenLDES's. SPieGeL makes them discoverable ([ADR 0006](../../adr/0006-resources-and-event-streams.md)).
- **Integrating data across domains.** Consumers combine resources themselves, by dereferencing, by replicating event streams or with SPARQL ([ADR 0006](../../adr/0006-resources-and-event-streams.md)). The portal's federated SPARQL editor does so in the visitor's browser ([ADR 0025](../../adr/0025-federated-query-in-the-portal.md)).
- **Indexes across domains**, such as labels or search terms gathered from several domains. They are stores of their own, filled by the loading chain; SPieGeL reads them like any data source ([ADR 0026](../../adr/0026-system-boundary.md)).
- **Other distributions of the data**, such as OGC API Features or WFS layers and downloads. They carry the things' URIs, so that SPieGeL's subject pages serve as their landing pages ([ADR 0007](../../adr/0007-uri-as-shared-identifier.md)).
- **Edge concerns that belong to the reverse proxy**, such as TLS termination, HSTS, generic request limits and flood protection. CORS and the real rate limits move into SPieGeL ([ADR 0022](../../adr/0022-edge-concerns.md)). So does the `303`, unless a deployment leaves it to the proxy ([ADR 0031](../../adr/0031-configure-endpoints-by-kind.md)).

## Phasing

The requirements are prioritised with MoSCoW (see [Traceability](../03-requirements/traceability.md)). The phases follow from that.

### Phase 1: basic service

Enough to publish a single public catalogue (for example a catalogue of simulation models) from a single SPARQL data source:

- configurable data sources (SPARQL first);
- configurable endpoints for documents, redirects, pages and static content, each with its own URI template, and a template for the URI of the resource that a document describes;
- descriptions defined by the configured queries, with a default profile and default queries ([ADR 0032](../../adr/0032-configured-queries-define-a-description.md)), paging of large properties and a ceiling on their size;
- content negotiation over the common RDF serialisations and HTML;
- simple HTML subject pages that also carry their data as embedded JSON-LD;
- a front page generated from the data it publishes (catalogues, thesauri, classes);
- a dataset description and a findable licence per domain;
- caching tied to the data version, and the response-time targets of [Performance and availability](../03-requirements/performance.md);
- rate limits per client, so that one client, such as a crawler, cannot take the data source's capacity from everyone else ([ADR 0022](../../adr/0022-edge-concerns.md)).

No authentication is needed in this phase, because the catalogue is public.

### Phase 2: successor to the predecessor

Everything needed to switch off the predecessor:

- several domains (tenants), each matched by host name or by an internal path prefix, in one deployment or in one per domain (open question 1);
- the full URI policy, including `ns` pages, documents with all their hash URIs, Skolem IRIs and ELI paths;
- a public SPARQL endpoint compatible with the existing browser components;
- content negotiation by profile;
- context-specific HTML templates per endpoint;
- authentication (OIDC) and access levels.

### Later

- non-RDF data sources: relational databases such as PostgreSQL and Trino translated per request by Ontop (R2RML), and CSV, JSON or XML files and Web APIs materialised with RML in the loading chain ([ADR 0009](../../adr/0009-ontop-for-relational-sources.md));
- full-text search across data sources;
- collection endpoints ([open question 45](../06-open-questions.md#architecture-and-operations)).

!!! note
    Phase 1 alone does **not** replace the predecessor. Switching off the predecessor requires phase 2.
