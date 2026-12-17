# API Contracts: Feature 001, Dereference a resource as RDF

The paths below are the defaults. A domain can configure other paths for its redirect and document endpoints, and can leave the redirect to its reverse proxy ([ADR 0031](../../../adr/0031-configure-endpoints-by-kind.md)). A path prefix by which the proxy addresses the domain is not part of these paths and never appears in a response.

## GET /id/{path}

**Purpose:** redirect from a thing to the document that describes it. **Spec requirement:** FR-1, Story 1.

Request: `GET` or `HEAD`, any `Accept`, optional format suffix and query string.

Response `303 See Other`: `Location` = the absolute `doc` URI from the tenant's base, with the suffix, at the end of the location's path, and the query string carried over. CORS headers. No body.

| Status | Condition | Body |
|---|---|---|
| 404 | no domain, no endpoint (a value that does not match its pattern included), trailing slash | problem `not-found` |
| 405 | method other than `GET` or `HEAD`, except a CORS preflight | problem `method-not-allowed`, `Allow: GET, HEAD` |
| 500 | unexpected failure | problem `internal-error`, `Cache-Control: no-store` |

## GET /doc/{path}[.ttl|.nt|.rdf|.jsonld|.rj][?_format=ttl|nt|rdf|jsonld|rj]

**Purpose:** the description of a thing in RDF. **Spec requirement:** FR-2, FR-3, Stories 2 and 3.

Request: `GET` or `HEAD`; the format from the suffix, then `_format`, then `Accept` (preference Turtle, JSON-LD, N-Triples, RDF/XML, RDF/JSON; no `Accept` gives Turtle).

Response `200 OK`: body in the chosen format; `Content-Type`; `Link` with `rel="alternate"` and `type` for the five suffix URLs; when negotiated by `Accept`, `Vary: Accept` and `Content-Location` = the suffix URL; `Content-Disposition: inline` with a file name such as `42.ttl`; CORS headers. The graph holds what the queries of the endpoint's default profile return, incoming relations included if they fetch them, and `foaf:primaryTopic` / `foaf:page`. The default queries fetch the subject's triples, blank nodes to three levels, and the label and type of linked IRIs.

| Status | Condition | Body |
|---|---|---|
| 400 | suffix and `_format` disagree; unreadable `Accept` | problem `invalid-request` |
| 404 | as for `/id`, or an empty description | problem `not-found` |
| 405 | method other than `GET` or `HEAD`, except a CORS preflight | problem `method-not-allowed`, `Allow: GET, HEAD` |
| 406 | nothing acceptable; unknown `_format`; RDF/XML asked for explicitly but impossible | problem `not-acceptable`; `Vary: Accept` when it depends on `Accept` |
| 500 | unexpected failure, or a configured query that SPieGeL itself cannot use | problem `internal-error`, `Cache-Control: no-store` |
| 502 | a data source failed, refused a query or returned an unreadable result | problem `source-error`, `Cache-Control: no-store` |
| 504 | a data source did not answer in time | problem `source-timeout`, `Cache-Control: no-store` |

## CORS preflight

A browser sends `OPTIONS` with `Origin` and `Access-Control-Request-Method` before some requests of a script, for example one with a `profile` in `Accept`. The response is `204`, with `Access-Control-Allow-Origin: *`, `Access-Control-Allow-Methods: GET, HEAD` and `Access-Control-Allow-Headers: *`, for any path.

## Problems

Every problem body: `{"type": "https://w3id.org/spiegel/problem/…", "title": "…", "status": 404, "detail": "…" (optional), "instance": "urn:uuid:…"}`.
