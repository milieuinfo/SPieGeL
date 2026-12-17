# 0030. Build on Spring's own features, use records for data and Lombok for logging

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

[ADR 0004](0004-technology-baseline.md) fixes the technologies and their versions, but not how the code uses them. Without shared conventions, each contributor solves the same problem differently: a hand-written mechanism next to one that Spring already offers, data classes with getters and setters next to records, and several ways to declare a logger.

SPieGeL is a Spring Boot application. The hexagonal design keeps Spring out of the model and the application modules ([module structure](../analysis/05-architecture/module-structure.md#dependency-rules)), so a convention about Spring can only apply to the modules that may depend on it.

One earlier choice pulls the other way. The [plan of feature 001](../specs/001-dereference-resource-as-rdf/plan.md) (decision 11) negotiates the RDF format in a class of its own, `FormatNegotiator`, because Spring MVC's defaults do not meet the specification. The [comparison](../specs/001-dereference-resource-as-rdf/spring-content-negotiation.md) also showed that every limit it found can be solved through Spring's extension points.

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

## Consequences

- The code stays close to what a Spring developer expects, and SPieGeL maintains less code of its own.
- Decision 11 of the plan of feature 001 is reversed: the format is negotiated by Spring MVC, extended where the specification asks for more. The acceptance criteria of feature 001 do not change. The comparison lists the extensions that they need, and their cost: more code, spread over several extension points, part of which relies on how Spring behaves internally. The tests per acceptance criterion guard this when Spring is upgraded.
- Records have no setters and cannot extend a class. A changed copy is made through the constructor.
- Lombok adds an annotation processor to the build, and IDEs need support for it. A new Java version may need a newer Lombok first.
- A class with `@Slf4j` needs the SLF4J API on its module's class path, also in the modules without Spring. SLF4J is an API without an implementation, so it does not break their independence of frameworks.
- The conventions are checked in review. `ArchitectureTest` enforces only the boundaries of decision 3.
