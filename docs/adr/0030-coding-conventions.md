# 0030. Build on Spring's own features, use records for data and Lombok for logging

- **Status:** Accepted
- **Date:** 2026-12-17
- **Amended:** 2026-12-17: added local development with Docker Compose (decision 6), for now with Fuseki as the triple store

## Context

[ADR 0004](0004-technology-baseline.md) fixes the technologies and their versions, but not how the code uses them. Without shared conventions, each contributor solves the same problem differently: a hand-written mechanism next to one that Spring already offers, data classes with getters and setters next to records, and several ways to declare a logger.

SPieGeL is a Spring Boot application. The hexagonal design keeps Spring out of the model and the application modules ([module structure](../analysis/05-architecture/module-structure.md#dependency-rules)), so a convention about Spring can only apply to the modules that may depend on it.

One earlier choice pulls the other way. The earlier plan of feature 001 (since withdrawn; it is in the history of this repository) negotiates, in its decision 11, the RDF format in a class of its own, `FormatNegotiator`, because Spring MVC's defaults do not meet the specification. The [comparison](../specs/001-dereference-resource-as-rdf/spring-content-negotiation.md) also showed that every limit it found can be solved through Spring's extension points.

## Decision

1. **Use the features of Spring Boot and Spring where possible and appropriate**, before writing a mechanism of our own. This applies to `spiegel-bootstrap` and the inbound web adapter. For example:

    | Concern | Use |
    |---|---|
    | Routing requests | request mappings (`@GetMapping` and the like) and handler methods |
    | Content negotiation | Spring MVC's content negotiation, with an `HttpMessageConverter` per kind of result |
    | Work around every request, such as request logging, authentication and rate limiting | servlet filters, handler interceptors and Spring Security |
    | CORS | Spring's CORS support |
    | Errors | `@RestControllerAdvice` and `ProblemDetail` ([ADR 0016](0016-problem-details-for-errors.md)) |
    | Configuration | `@ConfigurationProperties` with validation ([ADR 0028](0028-tenant-configuration-in-yaml.md)) |

2. **Where Spring's default does not meet a requirement, extend it through its extension points**, such as a `ContentNegotiationStrategy`, a message converter or a `ResponseBodyAdvice`. The requirement does not change to fit the default. A mechanism of our own is the last resort, and the reason for it is written down.
3. **The boundaries of the hexagon come first.** `spiegel-model` and `spiegel-application` stay free of Spring. Authorisation stays part of the use case, not of a filter only (NFR-SEC-03).
4. **Prefer Java records to JavaBeans** for classes that carry data: the domain model, the REST model, the configuration types of the adapters and `@ConfigurationProperties` classes, which Spring binds through the constructor. A record checks its invariants in its compact constructor, and copies collections so that it is immutable. A class remains the right choice for behaviour with dependencies, for mutable state, and where a library requires a JavaBean.
5. **Use Lombok for logging.** A class that logs is annotated with `@Slf4j` and uses the generated `log` field, instead of declaring a logger itself. Lombok is a compile-time dependency only (scope `provided`). It is not used to generate JavaBeans, because records cover that (decision 4).
6. **Local development uses Docker Compose, through Spring Boot's own support** (`spring-boot-docker-compose`). Starting SPieGeL with the Spring Boot Maven plug-in (`mvn -pl spiegel-bootstrap -am spring-boot:run`) also starts the external services it needs, such as a triple store with its SPARQL endpoint, and stopping SPieGeL stops them. Nobody starts them by hand or depends on a shared environment.
    - **The triple store is filled with a test dataset** from the repository when it starts, so that every developer sees the same data. The data is invented or public, never real personal data ([ADR 0018](0018-personal-data-in-requests-and-caches.md), decision 7).
    - **For now, the triple store is Apache Jena Fuseki.** The generic SPARQL adapter, `spiegel-adapter-out-sparqlendpoint`, uses it as its data source to describe a resource. This choice is provisional and concerns local development only: it can be changed later without a new ADR, and says nothing about the store in production.
    - **It is for development only.** `spring-boot-docker-compose` is an optional dependency of `spiegel-bootstrap`, which Spring Boot leaves out of the executable jar by default. Production uses the configured data sources.
    - **The address of the local store is in development configuration.** Spring Boot derives connections only for the services it knows, and a SPARQL endpoint is not one of them.
    - **The Compose file holds no internal host names and no real credentials**, because the repository is public.

## Consequences

- The code stays close to what a Spring developer expects, and SPieGeL maintains less code of its own.
- Decision 11 of that plan is reversed: the format is negotiated by Spring MVC, extended where the specification asks for more. The acceptance criteria of feature 001 do not change. The comparison lists the extensions that they need, and their cost: more code, spread over several extension points, part of which relies on how Spring behaves internally. The tests per acceptance criterion guard this when Spring is upgraded.
- Records have no setters and cannot extend a class. A changed copy is made through the constructor.
- Lombok adds an annotation processor to the build, and IDEs need support for it. A new Java version may need a newer Lombok first.
- A class with `@Slf4j` needs the SLF4J API on its module's class path, also in the modules without Spring. SLF4J is an API without an implementation, so it does not break their independence of frameworks.
- Developers need Docker with Compose on their machine. In return, SPieGeL runs locally with one command, without access to a shared store.
- The test dataset has to be maintained together with the configuration that uses it.
- Tests do not start the services by default (`spring.docker.compose.skip.in-tests` is `true`), so `mvn verify` still works without Docker.
- Fuseki speaks standard SPARQL 1.1, so local development covers the generic SPARQL adapter, but not what is specific to Virtuoso (`spiegel-adapter-out-virtuoso`). That needs a Virtuoso instance.
- The conventions are checked in review. `ArchitectureTest` enforces only the boundaries of decision 3.

*Amended on 2026-12-17:* **descriptions are an exception to "an `HttpMessageConverter` per kind of result" in decision 1.** The controller of a document endpoint writes the description itself, to memory, in the first acceptable format that works, and answers only then.

- **Why:** Spring chooses the format before the converter runs. Some descriptions cannot be written as RDF/XML, which shows only while writing. Spring then answers `500`, or a `200` that breaks off halfway, where feature 001 asks for the next acceptable format (AC-3.14, AC-3.15). The [study](../specs/001-dereference-resource-as-rdf/spring-content-negotiation.md) shows the work-arounds that a converter needs.
- **What stays:** the acceptable formats still come from a `ContentNegotiationStrategy`, Spring's own extension point.
- **The price:** every description is in memory as a whole before it is sent.
- **When to look at it again:** when descriptions have to be streamed (feature 002), or when HTML is added (feature 005). The choice is confined to `spiegel-adapter-in-rest`, and the tests per acceptance criterion do not depend on it.
