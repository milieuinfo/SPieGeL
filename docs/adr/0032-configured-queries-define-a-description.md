# 0032. Let the configured queries define the description of a resource

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

[ADR 0006](0006-resources-and-event-streams.md), decision 2, bounds every description to its subject: the subject's own properties, nested blank nodes, and the label and type of linked resources. Incoming relations are excluded (FR-RA-06 as it was).

That rule does not fit what SPieGeL is for. What is useful to know about a resource differs per domain and per kind of resource. A code list is little use without the concepts that refer to it, and a measurement may need more of its sensor than a label. The predecessor leaves this to its queries. SPieGeL already has the same means: each document endpoint has its own queries, per profile ([ADR 0031](0031-configure-endpoints-by-kind.md)), and these queries are trusted configuration ([ADR 0011](0011-query-policy.md)). A fixed rule in the code on top of that would overrule what a domain has configured.

## Decision

1. **The configured queries define the description.** A description is the merged result of the queries of one profile of one document endpoint. It may hold incoming relations, properties of linked resources, or anything else that the queries return.
2. **SPieGeL leaves nothing out and checks nothing.** It has no rule of its own for what belongs in a description. It only adds triples about the description itself: the links between the document and the resource (FR-URI-07), the link to the paged list of a large property (FR-RA-07), and the mark of an incomplete description (NFR-OPS-09). The ceiling on the number of triples (NFR-OPS-09) still applies; it limits the size, not the kind of triples, and a description that reaches it says so.
3. **Each profile has its own queries.** Two profiles of one endpoint can describe the same resource differently, for example a summary and a full description with incoming relations.
4. **There is always a default profile.** It applies when a client asks for no profile, or for one that does not exist:
    - an endpoint without profiles of its own uses the profile `default`, which SPieGeL ships with default queries;
    - an endpoint with one profile has that one as its default;
    - an endpoint with several names its default with `default-profile`. Without that, SPieGeL refuses the configuration.
5. **The default queries are configuration too.** As shipped, they fetch the resource's own triples, blank nodes to three levels deep, and the label and type of linked resources. They fetch no incoming relations, because some resources, such as a concept in a widely used code list, have a great many. A tenant replaces them under its own `profiles`, or an endpoint under its own.
6. **A description is empty when the queries return no triples at all.** That gives `404` (FR-URI-06).

This replaces decision 2 of ADR 0006, and its consequence that incoming relations are not part of a description.

## Consequences

- A domain decides what its descriptions hold, without a change to SPieGeL. The depth of blank nodes is no longer a setting: it is part of a query.
- The size and the content of a description are no longer predictable from a general rule. Whoever writes the queries keeps them in proportion, for example with a `LIMIT`. The time-out and the ceiling are the safety net.
- A query that fetches too much or too little is not noticed by SPieGeL. Tests on the configuration have to catch it.
- **A blank node and what hangs under it must come from one query.** Blank nodes have no identity across query results, so two queries that return the same one give two nodes after merging.
- **A resource that others only refer to can have a description.** If an endpoint's queries fetch incoming relations, a URI without triples of its own is answered with `200` as long as something refers to it. A query that should not do so has to require a triple of the resource itself. What this means for removed resources is [open question 49](../analysis/06-open-questions.md#architecture-and-operations).
- Incoming relations in a description do not replace the paged lists of [ADR 0015](0015-paged-lists-as-resources.md), which remain the way to go through a large number of them.
- A description can have more than one subject. JSON-LD is therefore an array of objects, with the resource first ([ADR 0017](0017-framed-json-ld-with-a-frozen-context.md), amended).
- A description is not necessarily what an event stream publishes for the same resource. Both still use the same URIs and come from the same data.
