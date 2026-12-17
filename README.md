# SPieGeL

**SPieGeL** is an open-source, configurable Linked Data publishing server. Every resource is served in the representation the client asks for: HTML for people, and Turtle, RDF/XML, N-Triples, JSON-LD or RDF/JSON for machines.

> *Spiegel* is Dutch for *mirror*. A mirror shows the same thing in a different form, which is what content negotiation does for a resource on `/doc/` and `/ns/`. The capitals honour the founders (**S**tijn, **Pie**ter and **Ge**ert), and the **L** stands for Linked Data.

## Status

Early development, not ready for production. The first feature works: SPieGeL answers the URIs of a configured domain with a description in five RDF formats ([feature 001](docs/specs/001-dereference-resource-as-rdf/spec.md)). There is no HTML, cache, SPARQL endpoint or access control yet.

SPieGeL is being built by the Flemish Government's Department of Environment and Spatial Development (Departement Omgeving). It will succeed a NetKernel-based Linked Open Data platform that serves several environmental data domains.

Documentation, including the full analysis and the architecture decisions, is published at <https://milieuinfo.github.io/SPieGeL/> (source in [`docs/`](docs/)).

## Goals

- **Content negotiation as a first-class concern.** One URI, many representations. This includes [content negotiation by profile](https://www.w3.org/TR/dx-prof-conneg/), so a client can ask for a lighter or a richer view of the same resource.
- **Configurable endpoints.** Everything SPieGeL serves is an endpoint of a configured kind: documents that describe resources, redirects, SPARQL endpoints, pages and static files. Each has its own URI template, data source and behaviour, so that any URI policy fits without new code.
- **URI policy out of the box.** SPieGeL follows the `id` / `doc` / `ns` pattern of the Flemish URI standard for data, with `303 See Other` from `/id/` to `/doc/`. Skolem IRIs (`/.well-known/genid/…`) are dereferenceable. A dedicated path structure is planned for [ELI](https://eur-lex.europa.eu/eli-register/about.html) legislative resources.
- **Hexagonal architecture.** A plain domain core, with data sources (SPARQL endpoints: triple stores first, relational databases through Ontop later; other non-RDF sources are materialised with RML before loading), renderers and identity providers behind ports and adapters.
- **Multi-tenant.** One stateless instance can serve one or several data domains, each matched by host name or by a path prefix set by the reverse proxy.
- **Access levels.** Each access level can be mapped to its own read-only credentials on the data source, so authorisation is enforced by the store as well as by the application.
- **Open by default.** CORS is open and a public SPARQL endpoint is available, in line with an open data policy.

## Technology

Java 21, Spring Boot 4 and Apache Jena 6, built with Maven. See [ADR 0004](docs/adr/0004-technology-baseline.md).

```shell
mvn verify      # build and test all modules; does not need Docker
```

## Running SPieGeL locally

With Docker running:

```shell
mvn -pl spiegel-bootstrap -am spring-boot:run
```

This also starts an Apache Jena Fuseki on port 3030 with a small, invented dataset, and stops it together with SPieGeL. Then try:

```shell
curl -iL http://localhost:8080/id/organisatie/42           # 303 to /doc/, and the description in Turtle
curl http://localhost:8080/doc/organisatie/42.jsonld       # another format, by suffix
curl 'http://localhost:8080/doc/organisatie/42?_format=nt' # or by parameter
curl -H 'Accept: application/rdf+xml' http://localhost:8080/doc/organisatie/42
curl http://localhost:8080/doc/installatie/1               # an endpoint with queries of its own
curl -i http://localhost:8080/doc/organisatie/999          # 404, as application/problem+json
curl -i http://localhost:8080/failing/1                    # 502, because its data source fails
```

| File in `spiegel-bootstrap` | Holds |
|---|---|
| `config/application-dev.yml` | the configuration for local development |
| `local/dataset.ttl` | the dataset; restart SPieGeL after a change |
| `compose.yaml` | the triple store |

None of these is part of the executable jar.

## Configuring SPieGeL

Everything that SPieGeL serves is configured in YAML, outside the jar:

```shell
java -jar spiegel-bootstrap-<version>.jar --spring.config.additional-location=file:/path/to/spiegel.yml
```

```yaml
spiegel:
  data-sources:
    store:
      kind: sparql
      url: https://store.example.org/sparql
      timeout: 10s                      # for the whole answer to one query; 10s is the default
  tenants:
    example:
      base: https://data.example.org    # every public URL starts with this
      match: { host: data.example.org } # or path-prefix; optional for a single tenant
      default-data-source: store
      endpoints:                        # optional: these two are the defaults
        thing:
          kind: redirect
          path: /id/{concept}/{id}
          location: /doc/{concept}/{id}
        description:
          kind: document
          path: /doc/{concept}/{id}
          resource: "{base}/id/{concept}/{id}"
          profiles:                     # optional: SPieGeL ships default queries
            full:
              queries:
                - CONSTRUCT { ?resource ?p ?o } WHERE { ?resource ?p ?o }
```

- The description of a resource is the combined result of the `CONSTRUCT` queries of its endpoint, in which SPieGeL fills in `?resource` ([ADR 0032](docs/adr/0032-configured-queries-define-a-description.md)). Endpoints are described in [ADR 0031](docs/adr/0031-configure-endpoints-by-kind.md).
- SPieGeL checks the configuration when it starts. If something is wrong, it names every problem and does not start.
- **Behind a reverse proxy**, set `server.tomcat.remoteip.internal-proxies` to a regular expression for the addresses of the proxy. SPieGeL ignores `X-Forwarded-*` headers from any other address, and trusts none by default.
- The log is JSON, one object per line. Set `logging.structured.format.console` to an empty value for plain text.
- `/admin/health` reports the health of the application.

## Data sources

SPieGeL only reads. Connect every data source with a **read-only account**, one per access level, that can only read what that level may see. SPieGeL's own checks on queries are defence in depth, not the security boundary. A store that cannot restrict graphs per account, such as QLever, may serve only one access level. See [ADR 0011](docs/adr/0011-query-policy.md).

## Related work

SPieGeL owes a debt to existing Linked Data front ends: [Pubby](https://github.com/cygri/pubby), [LodView](https://github.com/LodLive/LodView), [Trifid](https://github.com/zazuko/trifid), [ELDA](https://github.com/epimorphics/elda), [Prez](https://github.com/RDFLib/prez) and [grlc](https://github.com/CLARIAH/grlc). Its distinguishing features are the multi-tenant set-up, the authorisation per access level, the conformance to the URI policy, and the pluggable, hexagonal core.

## Licence

[MIT](LICENSE) © 2026 Vlaamse Overheid, Departement Omgeving.
