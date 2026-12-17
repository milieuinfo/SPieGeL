# Architecture decision records

An architecture decision record (ADR) captures one significant decision: its context, the decision itself and its consequences. ADRs are numbered and never deleted. A decision that is reversed gets a new ADR that supersedes the old one.

Use [`template.md`](template.md) for new records.

| No. | Title | Status |
|---|---|---|
| [0001](0001-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [0002](0002-documentation-as-markdown-with-mkdocs.md) | Documentation as Markdown, published with MkDocs | Accepted |
| [0003](0003-build-with-jenkins.md) | Build with the departmental Jenkins | Accepted |
| [0004](0004-technology-baseline.md) | Technology baseline | Accepted |
| [0005](0005-flux-design-system-for-html.md) | Use the Flux design system for HTML | Accepted |
| [0006](0006-resources-and-event-streams.md) | Publish resources and event streams as complementary forms | Accepted |
| [0007](0007-uri-as-shared-identifier.md) | Use the URI as the shared identifier in every distribution | Accepted |
| [0008](0008-neo4j-not-a-data-source.md) | Do not use Neo4j as a data source for SPieGeL | Accepted |
| [0009](0009-ontop-for-relational-sources.md) | Translate relational sources with Ontop, materialise other sources with RML | Accepted |
| [0010](0010-jena-graph-types-in-the-core.md) | Use Jena's graph types in the core, keep SPARQL out of it | Accepted |
| [0011](0011-query-policy.md) | Check callers' queries against a query policy before they run | Accepted |
| [0012](0012-tenant-configuration-as-rdf.md) | Describe tenants in RDF, with one generic template and exceptions | Superseded by [0028](0028-tenant-configuration-in-yaml.md) |
| [0013](0013-tenant-configuration-delivery.md) | Deliver tenant configuration as a versioned artefact | Accepted |
| [0014](0014-placement-of-linked-data-components.md) | Keep Linked-Data-specific components in SPieGeL, contribute generic ones to Flux | Accepted |
| [0015](0015-paged-lists-as-resources.md) | Serve large and follow-up data as paged Hydra lists | Accepted |
| [0016](0016-problem-details-for-errors.md) | Answer errors to machines with problem details (RFC 9457) | Accepted |
| [0017](0017-framed-json-ld-with-a-frozen-context.md) | Serve framed JSON-LD with a generated, frozen context | Accepted |
| [0018](0018-personal-data-in-requests-and-caches.md) | Minimise personal data from requests; leave personal data in the data to the store | Accepted |
| [0019](0019-findability.md) | Advertise entry points to search engines, with schema.org for datasets and terms | Accepted |
| [0020](0020-cache-key-and-entity-tag.md) | Key the cache by profile, and tag responses with data and configuration version | Accepted |
| [0021](0021-labels-of-external-vocabularies.md) | Take labels of external vocabularies from reviewed extracts in the configuration | Accepted |
| [0022](0022-edge-concerns.md) | Keep TLS and flood protection at the edge; move the 303, CORS and real rate limits into SPieGeL | Accepted |
| [0023](0023-event-stream-discovery-and-versions.md) | Link resources to their event streams from configuration, and serve versions as ordinary resources | Accepted |
| [0024](0024-json-ld-from-sparql-construct.md) | Compact JSON-LD from CONSTRUCT and DESCRIBE with the tenant's context, unless another form is asked for | Accepted |
| [0025](0025-federated-query-in-the-portal.md) | Offer federated queries in the portal, run by Comunica in the visitor's browser | Accepted |
| [0026](0026-system-boundary.md) | Draw SPieGeL's boundary by what answers requests, what runs in CI, what holds data, and what runs at the consumer | Accepted |
| [0027](0027-html-rendered-on-the-server.md) | Render HTML on the server, as one more format of the same description, with islands for interaction | Proposed |
| [0028](0028-tenant-configuration-in-yaml.md) | Configure tenants in YAML, bound by Spring in spiegel-bootstrap | Accepted |
| [0029](0029-route-resources-to-repositories-outside-the-core.md) | Route each resource to one repository by tenant and URI template, outside the core | Accepted |
| [0030](0030-coding-conventions.md) | Build on Spring's own features, use records for data and Lombok for logging | Accepted |
| [0031](0031-configure-endpoints-by-kind.md) | Configure endpoints by kind, and register them as Spring MVC routes | Accepted |
| [0032](0032-configured-queries-define-a-description.md) | Let the configured queries define the description of a resource | Accepted |
