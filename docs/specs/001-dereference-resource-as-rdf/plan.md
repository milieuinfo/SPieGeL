# Implementation plan: Feature 001

**Status:** Carried out
**Date:** 2026-12-17
**Specification:** [Dereference a resource as RDF](spec.md), [API contract](contracts/api.md)

The specification says *what* to build; this plan says in which order, what has been decided on the way, and which test proves what. It does not spell out code. Where the current code differs, the code changes: it is example code.

## Way of working

- One branch, `001-dereference-resource-as-rdf`, and one commit or more per step. A step is done when its acceptance criteria pass and `mvn verify` is green, without Docker.
- **Test first.** Each step starts with its failing tests. A criterion is proven end to end: a running SPieGeL on a random port, real HTTP requests, and a stub SPARQL endpoint. The test names the criterion in `@DisplayName`.
- The **stub** is the JDK's `HttpServer`, which runs the received query with Jena on a graph in memory. It can also fail, answer too late or return garbage, and it counts requests.
- Unit tests cover what has many cases: choosing the format, filling in templates, splitting a URI, finding overlaps.

## Design choices

Choices that outlive this plan are also recorded in [ADR 0030](../../adr/0030-coding-conventions.md) (choice 2) and [ADR 0031](../../adr/0031-configure-endpoints-by-kind.md) (choices 1, 9, 10 and 11), with when to revise them.

Choices 1 to 7 were tried on 2026-12-17 in a throwaway application on Spring Boot 4.1.3 and Jena 6.2.0, with some thirty requests for the difficult format, error and proxy cases. Not tried: a suffix after `{*path}`, and suffixes on a redirect.

1. **A format suffix is a route of its own.** Each document and redirect endpoint is registered once as configured and once per format, such as `/doc/{concept}/{id}.ttl`. Spring then prefers the route with the suffix, the pattern `{id:[0-9]+}` still holds, and other kinds of endpoint never see suffixes. Only for a template that ends in `{*path}`, where Spring allows nothing after the variable, does the controller take the suffix off itself. The routes do not name their methods to Spring: its own `405` looks at the path only, and would answer for a domain that does not exist. The controllers refuse other methods themselves.
2. **A `ContentNegotiationStrategy` of our own lists the acceptable formats** in order, from `_format` or `Accept`. The document controller calls it, writes the description to bytes in the first format that works, and only then builds the response with `Vary`, `Content-Location` and `Link`. The routes have no `produces`, and there is no message converter for graphs. The format is negotiated before the data source is asked, so that a request without an acceptable format costs no query; a resource that does not exist then gives `406` too. RDF/XML is written with Jena's plain writer, because its pretty one is slow for a large description. That is an exception to [ADR 0030](../../adr/0030-coding-conventions.md), recorded there, for one reason: a converter runs after the format is chosen, so falling back from RDF/XML to the next format (AC-3.15) then needs the work-arounds of the [study](spring-content-negotiation.md).
3. **Errors** come from one `@RestControllerAdvice` that sets `application/problem+json` itself, so that Spring does not negotiate the format of an error. Errors outside Spring MVC get the same body: an `ErrorController` for those of filters, and a Tomcat valve for requests that Tomcat refuses itself.
4. **One servlet filter** creates the request identifier, sets the CORS headers on every response and writes the one log entry. Spring's own CORS support only answers requests with an `Origin` header, which is not enough for NFR-OPEN-01. The filter also answers a browser's preflight request (`204`), for any header. Any other `OPTIONS` gives `405`, like every method but `GET` and `HEAD`.
5. **Tomcat handles the proxy headers** (`server.forward-headers-strategy: native`), from the addresses in `server.tomcat.remoteip.internal-proxies` only. That is empty in the packaged `application.yml`, because Spring Boot's default trusts every private address. Every deployment behind a proxy must set it.
6. **Queries are sent as text, not parsed by SPieGeL**, so that syntax of one store works (ADR 0011). `?resource` is filled in as an IRI with Jena's `ParameterizedSparqlString`. Jena's exceptions hold the query in their message, so neither the message nor the exception is logged or returned; the log names the data source, the endpoint, the kind of exception and the HTTP status. A query with `?resource` inside a quoted string is not sent and gives `500`: a URI with a quote in it could end that string and change the query (NFR-SEC-04). SPieGeL looks for quoted strings itself, because Jena does not check this for an IRI. The time-out covers the whole answer to a query, also one that stops halfway. The HTTP request has the same time-out, because otherwise the connection to a store that never answers stays open. SPieGeL does not follow a redirect of a data source (NFR-SEC-06).
7. **The default description is one query**, with a branch per level of blank nodes. Two queries that return the same blank node give two different nodes after merging.
8. **Queries of one profile run one after the other.** Running them at the same time comes with the bounded pools of feature 002.
9. **A template variable takes a whole path segment.** Its raw value is then simply that segment as sent, which is what the resource's URI is built from. A path with a semicolon gives `404`: Spring does not match what follows it, so the raw value could differ from the one that the pattern accepted. A client sends `%3B` instead. `/{name}-{version}` is refused at start-up.
10. **The overlap check is cautious.** Two templates of equal precedence are refused unless a literal segment tells them apart. Two different patterns in the same place count as overlapping, because SPieGeL cannot tell whether they are. Two templates are also refused if a format suffix changes which one is more specific: Spring counts the length of a variable's pattern only if a suffix follows it.
11. **Without a configured tenant, SPieGeL does not start.** The packaged `application.yml` holds no tenant and no address; local development has its own profile.
12. **Every request has a virtual thread** (`spring.threads.virtual.enabled`), so that requests that wait for a slow data source do not hold up the others. The number of requests that wait for one data source has no limit until the bounded pools of feature 002.

## Steps

### 1. Configuration

`spiegel-bootstrap` binds the YAML of [ADR 0031](../../adr/0031-configure-endpoints-by-kind.md) to records, validates it, applies the defaults, and maps it to configuration types of the web and the SPARQL adapter. Replaces `ApplicationProperties`, `RestAdapterConfiguration` and the values in `application.yml`.

**Proves:** AC-5.4, AC-5.5, AC-5.6, AC-5.7, AC-5.10, AC-5.11.

### 2. Routes, redirects and errors

`spiegel-adapter-in-rest` registers the routes at start-up, finds the tenant with a `RequestCondition`, and answers redirects. The filter and the error handling are complete after this step. Replaces `ResourceController` with a controller per kind.

**Proves:** AC-1.1 to AC-1.6, AC-1.9, AC-1.10, AC-2.8, AC-4.1, AC-4.6, AC-4.7, AC-4.8, AC-5.9.

### 3. Describing a resource, in Turtle

- `spiegel-model`: `SpResource` gets the fields of ADR 0031, decision 11, and one method that returns the URI. Whether the document's fragments are included is left out until a feature builds `describes`. Jena's `Graph` replaces Commons RDF in every module, with its mappers, and `ArchitectureTest` checks ADR 0010.
- `spiegel-application`: `GetResourceService` gives *not found* for an empty result and adds the links of FR-URI-07. The outbound port gets exceptions for a source that fails and one that is too late.
- `spiegel-adapter-out-sparqlendpoint`: queries per endpoint and profile, the default queries as a resource file, time-out, merging. One repository per data source; the routing repository of [ADR 0029](../../adr/0029-route-resources-to-repositories-outside-the-core.md) is in `spiegel-bootstrap`. The factory per kind of adapter from that ADR comes with the second kind of data source.

**Proves:** AC-1.7, AC-2.1 to AC-2.4, AC-2.6, AC-2.9 to AC-2.12, AC-4.2 to AC-4.5, AC-4.9, AC-5.1, AC-5.2, AC-5.8, AC-5.12.

### 4. The five formats

The negotiation strategy, the writers, the fallback for RDF/XML, and the response headers.

**Proves:** AC-1.8, AC-2.5, AC-3.1 to AC-3.17.

### 5. Local development and closing

- Docker Compose with Fuseki and an invented dataset that covers every story, started by `mvn -pl spiegel-bootstrap -am spring-boot:run` (ADR 0030, decision 6). The image is `secoresearch/fuseki`, because Apache publishes none, and this one has the same version of Jena as SPieGeL and also runs on ARM. The dataset is copied into a local image instead of mounted, because Docker Desktop mounts only the folders it is allowed to. The shared configuration is in `config/application-dev.yml`; `application-local.yml` stays free for personal settings, which git ignores.
- Structured logging, checked against [ADR 0018](../../adr/0018-personal-data-in-requests-and-caches.md).
- One measurement of the two performance requirements, with the result in this plan.
- README: how to run and configure SPieGeL. Tick the criteria in the specification, and run a code review in a fresh session.

**Proves:** the non-functional requirements; by hand, every story against Fuseki.

## Measured performance

Measured on 2026-12-17 with the executable jar on a laptop (Apple M5 Pro). The data source was a stub on the same machine that waits 45 ms and then returns 100 triples; the clients ran there too. Each row is 2,000 requests for different resources, after 200 requests to warm up. *Added* is the time of the whole request minus the time that the stub spent on it.

| Request | Clients at the same time | Added, median | Added, 95th percentile | Required |
|---|---|---|---|---|
| Description in Turtle | 10 | 3.4 ms | 6.9 ms | 50 ms |
| | 50 | 3.5 ms | 5.8 ms | |
| Description in RDF/XML | 10 | 3.2 ms | 7.3 ms | 50 ms |
| | 50 | 3.2 ms | 8.8 ms | |
| Description in JSON-LD | 10 | 3.2 ms | 8.3 ms | 50 ms |
| | 50 | 4.6 ms | 10.6 ms | |
| Redirect | 10 | 0.2 ms | 0.5 ms | 20 ms |
| | 50 | 0.4 ms | 0.9 ms | |

Of the first 200 requests after the start, with 10 clients, the 95th percentile was 16.8 ms and the slowest 133 ms. Both requirements are met. The numbers say nothing about a real store or a network.

JSON-LD first took 133 ms at the 95th percentile with 50 clients, because `jakarta.json` looked for its implementation again for every value, in all jars of the executable jar. `DocumentController` now prevents that. Tests do not show this, because they do not run from the executable jar.

## Known limits

- **JSON-LD is slow for a property with thousands of values**, because the library that Jena uses compares every value with all earlier ones. One property with 2,000 values adds 53 ms, with 4,000 values 196 ms and with 8,000 values 748 ms, where Turtle takes 6 to 13 ms. No time-out covers writing, so a few requests for a very large resource can keep the processor busy. The ceiling on the size of a description in feature 002 (NFR-OPS-09) has to take this into account.

## Code review

A review in a fresh session on 2026-12-17 reported eleven findings, each reproduced on a running SPieGeL. Ten are solved, with a test: connections that stayed open after a time-out, `?resource` inside a single-quoted string, slow data sources that held up other requests, `OPTIONS`, the order of routes with a suffix, patterns with an anchor, errors that were not logged or had the wrong status, query values in Tomcat's own log entries, configuration that could never work, and the file name of a download. The eleventh is the known limit of JSON-LD above.

## Not in this plan

AC-2.7 is deferred and AC-5.3 withdrawn. The modules `spiegel-adapter-out-virtuoso` and `spiegel-adapter-out-elastic` change only where the move to Jena's `Graph` requires it.
