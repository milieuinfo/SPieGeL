# Spike: a default HTML page for every description

- **Status:** spike, not for merging. It lives on the branch `spike/html-default-page` only.
- **Date:** 2026-12-17
- **Question:** what does a resource page look like if SPieGeL applies today what the analysis and the decisions already say about HTML, to the descriptions of feature 001?

Feature 005 (HTML) has no specification yet, and the template engine ([open question 9](../analysis/06-open-questions.md#front-end)) and the presentation rules (open question 21) are not decided. The spike decides neither. It shows a result, and lists what feature 005 will have to decide.

## Trying it

On the branch `spike/html-default-page`, start SPieGeL as `CONTRIBUTING.md` describes, for example with `mvn -pl spiegel-bootstrap -am spring-boot:run`, and open a page in a browser:

| Page | What it shows |
|---|---|
| `http://localhost:8080/doc/organisatie/42` | labels in two languages, linked resources by their labels, an address nested three blank nodes deep with a point, a contact point with two sets of opening hours, an RDF list |
| `http://localhost:8080/doc/organisatie/42?lang=en` | the same page, with English labels |
| `http://localhost:8080/doc/organisatie/7` | three branches as one `MULTIPOINT` literal on the resource |
| `http://localhost:8080/doc/installatie/1` | a point from `geo:lat` and `geo:long`, the site as a polygon, incoming relations |
| `http://localhost:8080/doc/installatie/2` | a polygon |
| `http://localhost:8080/doc/installatie/3` | a line with its coordinate reference system named, and a point in Lambert 72 that the map cannot show |
| `http://localhost:8080/doc/organisatie/43` | a property without a label |
| `http://localhost:8080/doc/emissie/1` | a measurement as a blank node, with a unit, a year and a measuring point |

All data is invented. It is in `spiegel-bootstrap/local/dataset.ttl`, to which the spike adds geometries and blank nodes.

## What the page does

| What | Source |
|---|---|
| A browser, and a client without `Accept` or with only `*/*`, gets HTML; `/doc/…/42.html` and `?_format=html` ask for it explicitly. The RDF formats work as before. | FR-CN-08, [ADR 0027](../adr/0027-html-rendered-on-the-server.md) (decision 1) |
| The label of the resource is the title. Language preference: the language of `?lang=`, then no language tag, then `nl`, then `en`, then any. | FR-HTML-01, FR-HTML-10, FR-HTML-12 |
| The types, with their labels, above the title | FR-HTML-01 |
| Blocks in the order of the predecessor: Labels, Location, Properties, Outgoing relations, Incoming relations, Documents, and the triples about the page itself | [Data-dependent HTML rendering](../analysis/02-current-platform/html-rendering.md) |
| Every IRI is a link to that IRI, with its label as the text where the description has one; otherwise the IRI, or a short name for a property or a type | FR-HTML-10 |
| A literal shows its language tag and its datatype; blank nodes are nested | [Design system](../analysis/03-requirements/design-system.md), "RDF term" |
| A map of the geometries, as an island; without JavaScript, the geometries are listed as text | ADR 0027 (decision 3), FR-HTML-07 |
| The subject IRI in the markup (`about`), `<link rel="alternate">` per RDF format, and the description embedded as JSON-LD | FR-HTML-04 |
| Links to the other formats at the bottom of the page, and `Link` headers for HTML too | FR-HTML-01, FR-CN-04 |
| A stylesheet of its own, and a strict `Content-Security-Policy` without inline scripts or styles | NFR-UI-03 |
| Text from the data is escaped everywhere, also in the embedded JSON-LD | NFR-SEC-05 |

## Choices made for the spike

These are choices for a spike, not decisions. Each one can be made differently in feature 005.

- **Rendered on the server, in the web adapter.** HTML is one more format of `RdfFormat`, written from the same description as the RDF formats, in `spiegel-adapter-in-rest` (ADR 0027, decision 1 and consequences). The core does not change.
- **Thymeleaf as the template engine.** Spring Boot has a starter and auto-configuration for it ([ADR 0030](../adr/0030-coding-conventions.md): Spring first), it escapes output by context, and its templates are plain HTML. JTE, the other candidate, is compiled, faster and type-safe, but does not come from Spring. Open question 9 stays open.
- **No JavaScript, except the map island.** ADR 0027 requires that every page works with JavaScript switched off (decision 4). JavaScript only adds islands: the map, the global header, the incoming relations and the tree, and the SPARQL editor. Those are Flux components, and Flux is not available here (next point). What remains is what the server must deliver anyway: content that search engines, link previews and screen readers read as it is sent.
- **No Flux.** Flux ([ADR 0005](../adr/0005-flux-design-system-for-html.md)) comes from the department's internal package registry, and its licence for external contributors is open question 22, so it cannot be used in this public repository. A small stylesheet follows Flux's page layout instead: a header, a title, blocks that can be folded, and a footer.
- **Presentation rules in code.** The rules of the predecessor (which predicate goes into which block) are fixed in `PageBuilder`. FR-HTML-06 wants them configurable, per tenant with shared defaults.

## How the map works

1. The server finds every geometry of the resource and of its blank nodes, up to five levels deep: WKT literals (`geosparql:wktLiteral`), under any property, and a pair of `geo:lat` and `geo:long`.
2. It writes each one into the page as it is in the data, in a `data-wkt` attribute, and also as visible text. The map needs no request of its own ([request flow](../analysis/05-architecture/request-flow.md#rendering-html), "Rendering HTML", step 3).
3. The script `/_spiegel/map.js` reads those attributes, parses the WKT (`POINT`, `LINESTRING`, `POLYGON` and their `MULTI` forms) and draws them with [Leaflet](https://leafletjs.com/) on OpenStreetMap tiles. A tooltip names where in the description each geometry is. Labels from the data are set as text, never as HTML.
4. Leaflet comes from Maven Central as a WebJar, so the build needs no Node.js. SPieGeL serves it at `/_spiegel/leaflet/`.
5. Only WGS84 is shown: WKT without a coordinate reference system, or with CRS84. Any other system is listed as text, with a note that the map cannot show it.
6. The `Content-Security-Policy` allows scripts and styles from SPieGeL only, and images from SPieGeL and the tile server. Leaflet works under it: the browser reported no violations.
7. A page without a geometry has no map and loads no script.

## What the spike taught

### About the data and the queries

1. **Most properties have no readable name.** The page shows `adres` or `exploiteert` instead of a label, because the description holds no labels of its properties. An HTML profile needs a label query of its own, as the [request flow](../analysis/05-architecture/request-flow.md#rendering-html) foresees (step 1), and the shared labels of external vocabularies of [ADR 0021](../adr/0021-labels-of-external-vocabularies.md).
2. **The queries decide what the page can show** ([ADR 0032](../adr/0032-configured-queries-define-a-description.md)). Incoming relations appear only where the queries fetch them: installation 1 has them, organisation 42 does not. The installations' own queries fetched no blank nodes either, so they had no geometries until the spike added one level of blank nodes to those queries. They also fetch no labels of linked resources, which is why their geometries show `geosparql:Geometry` instead of "Geometrie". A lighter or richer default profile for HTML (request flow, step 7) has to take this into account.
3. **A blank node must come from one query.** A blank node that two queries return becomes two nodes, so the extra level of blank nodes was added to the existing query, not as a query of its own. The default description query already says so.
4. **An RDF list is unreadable.** In RDF a list is a chain of blank nodes (`rdf:first`, `rdf:rest`, `rdf:nil`), and that is what the page shows. Feature 005 must recognise lists and show them as lists.
5. **The triples about the page itself** (`foaf:page`, `foaf:primaryTopic`, FR-URI-07) need a place. The spike keeps them out of the incoming relations and shows them, folded, in blocks of their own. Whether a visitor needs to see them is for feature 005 to decide.

### About the map

6. **Lambert 72 is not on the map.** FR-HTML-07 requires it, and Flux's map uses it by default. The script would have to reproject coordinates, with a library such as proj4js, or with Flux's map itself.
7. **The tiles of OpenStreetMap are fit for testing only.** Their usage policy does not allow heavy use. For production a Flemish basemap, such as the GRB, is the obvious choice, and its host must then be added to the `Content-Security-Policy`.

### About serving HTML

8. **HTML as the default changes feature 001.** Its acceptance criterion AC-3.4 says that a request without `Accept` gets Turtle, and the `curl` examples in the README rely on that. On the spike branch, those tests ask for Turtle explicitly, and the test of AC-3.4 now expects HTML, as FR-CN-08 asks.
9. **Static files need a decision.** Feature 001 deliberately serves nothing from the classpath (`spring.web.resources.add-mappings: false`). The spike opens only `/_spiegel/` and `/_spiegel/leaflet/`, for every domain. That path can collide with a domain's own paths, and does not work behind a path prefix. A browser also keeps the stylesheet for an hour, so its name needs a version or a content hash.
10. **Layout errors show only in a browser.** An error in the stylesheet left large empty gaps that every test on the HTML text missed. Screenshots in a headless browser found it. The end-to-end tests of feature 005 (NFR-Q-02) should look at rendered pages, with JavaScript on and off.
11. **`?lang=` changes only the data.** The interface texts, such as the titles of the blocks, are in English only. FR-HTML-12 also covers them, and open question 27 asks which languages the interface offers.

### About the code

12. **Thymeleaf worked without problems**, including a fragment that calls itself for nested blank nodes. Its speed was not measured. That measurement, against JTE, belongs to open question 9 (NFR-PERF-01 applies to HTML too).
13. **`RdfFormat` now holds HTML**, which is not an RDF format. Feature 005 should rename it, for example to `Format`, or split serialisation and rendering into two implementations of one interface, as ADR 0027 foresees.

## Not in the spike

Flux and its components; the other islands (global header, incoming relations, hierarchy, SPARQL editor); HTML error pages (errors stay `application/problem+json`); labels of external vocabularies; presentation rules per tenant; front pages and the portal; Lambert 72 on the map; an accessibility audit; performance measurements.

## Where the code is

All of it is in `spiegel-adapter-in-rest`:

| File | What |
|---|---|
| `controller/RdfFormat.java` | HTML as the first format |
| `controller/DocumentController.java` | writes HTML instead of RDF, with the `Content-Security-Policy` |
| `controller/html/PageBuilder.java` | turns a description into the page: blocks, labels, values, geometries |
| `controller/html/ResourcePage.java` | what the template receives |
| `controller/html/HtmlRenderer.java` | Thymeleaf |
| `controller/html/AssetConfiguration.java` | serves `/_spiegel/` |
| `resources/templates/resource.html`, `properties.html` | the page, and the properties, which call themselves for blank nodes |
| `resources/static/_spiegel/spiegel.css`, `map.js` | the stylesheet and the map island |

The tests are in `spiegel-bootstrap`, in `HtmlTest`.
