# Glossary

**Access level**
:   A classification of data by sensitivity. The predecessor uses five levels: *public*, *internal*, *confidential*, *secret* and *top secret*. A user's level is derived from roles in an identity token. *Public*, the lowest level, is the level of an unauthenticated client.

**Content negotiation**
:   The HTTP mechanism by which one URI returns different representations, chosen by the client's `Accept` header. See [RFC 9110 §12](https://www.rfc-editor.org/rfc/rfc9110#section-12).

**Content negotiation by profile**
:   Negotiating not only the *format* but also the *profile* of a representation, such as a lighter or richer description, or the same data in another model. See the W3C draft [Content Negotiation by Profile](https://www.w3.org/TR/dx-prof-conneg/).

**Data source**
:   A store that SPieGeL reads from. Initially a SPARQL endpoint; later possibly a relational database exposed as a SPARQL endpoint by Ontop through an R2RML mapping. Other non-RDF sources (files, Web APIs) reach SPieGeL only after an RML processor has loaded them into a store.

**Dereference**
:   To look up a URI over HTTP and get something useful back.

**Description**
:   What SPieGeL returns about a resource: the merged results of the queries configured for a document endpoint and a profile. See [ADR 0032](../../adr/0032-configured-queries-define-a-description.md).

**Domain** (also *tenant*)
:   A coherent body of published data with its own host name, data source and URI space, for example `imjv` (the Integrated Environmental Annual Report).

**ELI**
:   [European Legislation Identifier](https://eur-lex.europa.eu/eli-register/about.html). A URI scheme and ontology for legislation and legal decisions, with its own hierarchical path structure.

**Endpoint**
:   A URI template of a domain with the configuration to handle the requests that match it. Its *kind* says what it does: describe a resource (*document endpoint*), redirect, run SPARQL queries, show a page or serve static files. See [ADR 0031](../../adr/0031-configure-endpoints-by-kind.md). Not to be confused with a *SPARQL endpoint* that SPieGeL reads from, which is a data source.

**Event stream** (also *LDES*)
:   A [Linked Data Event Stream](https://semiceu.github.io/LinkedDataEventStreams/): an append-only collection of versions of resources, fragmented so that a client can replicate it and stay in sync. Complementary to SPieGeL's resource endpoints, which serve the current state (see [ADR 0006](../../adr/0006-resources-and-event-streams.md)).

**Hash URI**
:   A URI with a fragment, such as `/ns/cbb#Exploitatie`, that identifies a thing described in the document at the URL before the `#`. A client does not send the fragment to the server. See [Cool URIs §4.1](https://www.w3.org/TR/cooluris/#hashuri).

**Hexagonal architecture** (also *ports and adapters*)
:   An architecture in which the domain core depends only on interfaces (*ports*). Technology-specific code (*adapters*) implements or calls those interfaces. See [Hexagonal design](../05-architecture/hexagonal-design.md).

**`id` / `doc` / `ns`**
:   The three URI types of the Flemish URI standard for data. `id` identifies a thing, `doc` is the web document about it, and `ns` is a vocabulary namespace. A request for an `id` URI is answered with `303 See Other` to the matching `doc` URI. They are SPieGeL's defaults; a domain can configure other patterns.

**Predecessor**
:   The NetKernel-based Linked Open Data platform that SPieGeL replaces.

**Profile**
:   A named specification that a representation conforms to, for example "summary" or "full", or "Data Cube" versus "SOSA observation". In SPieGeL, each profile of a document endpoint has its own queries, and one of them is the default.

**R2RML**
:   [RDB to RDF Mapping Language](https://www.w3.org/TR/r2rml/). A W3C Recommendation (2012) for exposing relational data as RDF. Generalised by RML. Ontop uses R2RML to translate SPARQL queries into SQL per request.

**Resource URI template**
:   The template with which a document endpoint builds the URI of the resource it describes, from the variables of its own URI template.

**RML**
:   [RDF Mapping Language](https://rml.io/). A declarative language for generating RDF from heterogeneous sources: relational databases, CSV, JSON, XML, Web APIs and streams. It generalises R2RML and is specified in modules (RML-Core, RML-IO, RML-CC, RML-FNML, RML-Star, RML-LV) by the W3C Knowledge Graph Construction Community Group.

**Skolem IRI**
:   An IRI that replaces a blank node, conventionally under `/.well-known/genid/`. See [RDF 1.1 Concepts §3.5](https://www.w3.org/TR/rdf11-concepts/#section-skolemization).

**URI template**
:   A pattern such as `/doc/{concept}/{id}` that SPieGeL matches against incoming requests. It may hold variables and patterns. Each endpoint has one.
