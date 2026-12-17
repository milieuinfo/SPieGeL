package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.ResourcePage.Block;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.ResourcePage.Link;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.ResourcePage.Property;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.ResourcePage.Text;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.ResourcePage.Value;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;

/**
 * Turns a description into a {@link ResourcePage}, with the rules of the predecessor's subject
 * pages (analysis, "Data-dependent HTML rendering"), fixed in code for this spike. Feature 005
 * makes them configurable (FR-HTML-06, open question 21).
 */
public final class PageBuilder {

  private static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
  private static final String RDFS = "http://www.w3.org/2000/01/rdf-schema#";
  private static final String SKOS = "http://www.w3.org/2004/02/skos/core#";
  private static final String DCT = "http://purl.org/dc/terms/";
  private static final String XSD = "http://www.w3.org/2001/XMLSchema#";
  private static final String GEO = "http://www.w3.org/2003/01/geo/wgs84_pos#";
  private static final String GEOSPARQL = "http://www.opengis.net/ont/geosparql#";
  private static final String WKT = GEOSPARQL + "wktLiteral";
  private static final String CRS84 = "http://www.opengis.net/def/crs/OGC/1.3/CRS84";
  private static final Pattern CRS = Pattern.compile("^\\s*<([^>]*)>");

  private static final Node TYPE = NodeFactory.createURI(RDF + "type");

  /** The predicates of a label, the first preferred when languages are equal (FR-HTML-10). */
  private static final List<Node> LABELS =
      List.of(
          NodeFactory.createURI(RDFS + "label"),
          NodeFactory.createURI(SKOS + "prefLabel"),
          NodeFactory.createURI(DCT + "title"));

  private static final Map<String, String> PREFIXES =
      Map.ofEntries(
          Map.entry("rdf", RDF),
          Map.entry("rdfs", RDFS),
          Map.entry("skos", SKOS),
          Map.entry("dct", DCT),
          Map.entry("xsd", XSD),
          Map.entry("geo", GEO),
          Map.entry("geosparql", GEOSPARQL),
          Map.entry("foaf", "http://xmlns.com/foaf/0.1/"),
          Map.entry("dcat", "http://www.w3.org/ns/dcat#"),
          Map.entry("locn", "http://www.w3.org/ns/locn#"),
          Map.entry("owl", "http://www.w3.org/2002/07/owl#"));

  private static final Pattern LANGUAGE = Pattern.compile("[A-Za-z]{1,8}(-[A-Za-z0-9]{1,8})*");

  private static final int DEPTH = 5;

  /** The blocks, in the order of the predecessor. */
  private enum Category {
    LABELS("Labels", true),
    LOCATION("Location", true),
    PROPERTIES("Properties", true),
    OUTGOING("Outgoing relations", true),
    INCOMING("Incoming relations", false),
    DOCUMENTS("Documents", false),
    PAGE("About this page", false);

    private final String title;
    private final boolean open;

    Category(String title, boolean open) {
      this.title = title;
      this.open = open;
    }
  }

  private static final Set<String> LABEL_PREDICATES =
      Set.of(
          RDFS + "label", SKOS + "prefLabel", SKOS + "altLabel", DCT + "title", DCT + "identifier");
  private static final Set<String> HIDDEN = Set.of(RDF + "type", SKOS + "hiddenLabel");
  private static final Set<String> LOCATION_PREDICATES =
      Set.of(
          GEO + "lat",
          GEO + "long",
          "http://www.w3.org/ns/locn#geometry",
          GEOSPARQL + "hasGeometry",
          GEOSPARQL + "asWKT");
  private static final Set<String> DOCUMENT_PREDICATES =
      Set.of(RDFS + "isDefinedBy", "http://xmlns.com/foaf/0.1/page");

  private final Graph graph;
  private final List<String> languages;

  private PageBuilder(Graph graph, List<String> languages) {
    this.graph = graph;
    this.languages = languages;
  }

  /**
   * @param language the language that the visitor asked for with {@code ?lang=}, or {@code null}
   */
  public static ResourcePage build(
      Graph description,
      String iri,
      String documentUri,
      String site,
      String language,
      List<ResourcePage.Alternate> alternates,
      String jsonLd) {
    List<String> languages = new ArrayList<>();
    if (language != null && LANGUAGE.matcher(language).matches()) {
      languages.add(language.toLowerCase(Locale.ROOT));
    }
    // The predecessor's preference: no language, then Dutch, then English
    languages.addAll(List.of("", "nl", "en"));
    return new PageBuilder(description, languages).page(iri, documentUri, site, alternates, jsonLd);
  }

  private ResourcePage page(
      String iri,
      String documentUri,
      String site,
      List<ResourcePage.Alternate> alternates,
      String jsonLd) {
    Node subject = NodeFactory.createURI(iri);
    Map<Category, Map<Node, List<Node>>> blocks = new LinkedHashMap<>();
    for (Category category : Category.values()) {
      blocks.put(category, new LinkedHashMap<>());
    }
    graph
        .find(subject, Node.ANY, Node.ANY)
        .forEach(
            triple -> {
              Category category = category(triple);
              if (category != null) {
                add(blocks.get(category), triple.getPredicate(), triple.getObject());
              }
            });
    // Not from the document that describes it: that has a block of its own
    Node document = NodeFactory.createURI(documentUri);
    graph
        .find(Node.ANY, Node.ANY, subject)
        .filterDrop(triple -> triple.getSubject().equals(subject))
        .filterDrop(triple -> triple.getSubject().equals(document))
        .forEach(
            triple ->
                add(blocks.get(Category.INCOMING), triple.getPredicate(), triple.getSubject()));
    if (!document.equals(subject)) {
      graph
          .find(document, Node.ANY, Node.ANY)
          .forEach(
              triple -> add(blocks.get(Category.PAGE), triple.getPredicate(), triple.getObject()));
    }

    List<Block> shown = new ArrayList<>();
    blocks.forEach(
        (category, properties) -> {
          if (!properties.isEmpty()) {
            shown.add(
                new Block(
                    category.title, category.open, properties(properties, new HashSet<>(), 0)));
          }
        });
    List<Link> types =
        graph
            .find(subject, TYPE, Node.ANY)
            .mapWith(Triple::getObject)
            .filterKeep(Node::isURI)
            .mapWith(this::term)
            .toList()
            .stream()
            .sorted(Comparator.comparing(Link::text, String.CASE_INSENSITIVE_ORDER))
            .toList();
    Node label = label(subject);
    Text title =
        label == null
            ? new Text(iri, null)
            : new Text(label.getLiteralLexicalForm(), language(label));
    List<ResourcePage.Geometry> geometries = new ArrayList<>();
    geometries(subject, title.text(), geometries, new HashSet<>(), 0);
    return new ResourcePage(iri, site, title, types, shown, geometries, alternates, escape(jsonLd));
  }

  private static Category category(Triple triple) {
    String predicate = triple.getPredicate().getURI();
    Node object = triple.getObject();
    if (HIDDEN.contains(predicate)) {
      return null;
    }
    if (LABEL_PREDICATES.contains(predicate)) {
      return Category.LABELS;
    }
    if (LOCATION_PREDICATES.contains(predicate) || isWkt(object)) {
      return Category.LOCATION;
    }
    if (DOCUMENT_PREDICATES.contains(predicate)) {
      return Category.DOCUMENTS;
    }
    return object.isURI() ? Category.OUTGOING : Category.PROPERTIES;
  }

  private static boolean isWkt(Node node) {
    return node.isLiteral() && WKT.equals(node.getLiteralDatatypeURI());
  }

  /**
   * Finds the geometries of a node and of its blank nodes: WKT literals, and a pair of {@code
   * geo:lat} and {@code geo:long}. The page writes them as they are; the map reads them (request
   * flow, "Rendering HTML", step 3).
   */
  private void geometries(
      Node node, String where, List<ResourcePage.Geometry> found, Set<Node> seen, int depth) {
    if (depth > DEPTH || !seen.add(node)) {
      return;
    }
    Node latitude = first(node, GEO + "lat");
    Node longitude = first(node, GEO + "long");
    if (latitude != null && longitude != null) {
      found.add(
          new ResourcePage.Geometry(
              "POINT(%s %s)"
                  .formatted(longitude.getLiteralLexicalForm(), latitude.getLiteralLexicalForm()),
              where + " · geo:lat, geo:long",
              true));
    }
    for (Triple triple : graph.find(node, Node.ANY, Node.ANY).toList()) {
      Node object = triple.getObject();
      String at = where + " · " + term(triple.getPredicate()).text();
      if (isWkt(object)) {
        String wkt = object.getLiteralLexicalForm();
        Matcher crs = CRS.matcher(wkt);
        found.add(new ResourcePage.Geometry(wkt, at, !crs.find() || crs.group(1).equals(CRS84)));
      } else if (object.isBlank()) {
        geometries(object, at, found, seen, depth + 1);
      }
    }
  }

  private Node first(Node node, String predicate) {
    return graph
        .find(node, NodeFactory.createURI(predicate), Node.ANY)
        .mapWith(Triple::getObject)
        .filterKeep(Node::isLiteral)
        .nextOptional()
        .orElse(null);
  }

  private static void add(Map<Node, List<Node>> properties, Node predicate, Node value) {
    properties.computeIfAbsent(predicate, key -> new ArrayList<>()).add(value);
  }

  /** Labels first, then the other predicates by their label; values by their text. */
  private List<Property> properties(Map<Node, List<Node>> properties, Set<Node> seen, int depth) {
    List<Property> result = new ArrayList<>();
    properties.forEach(
        (predicate, values) ->
            result.add(
                new Property(
                    term(predicate),
                    values.stream()
                        // A type, also of a blank node, is shown as the types under the title
                        .map(
                            value ->
                                predicate.equals(TYPE) && value.isURI()
                                    ? new Value(term(value), null, null, null, null)
                                    : value(value, seen, depth))
                        .sorted(Comparator.comparing(PageBuilder::sortKey))
                        .toList())));
    result.sort(
        Comparator.comparingInt((Property property) -> labelRank(property.predicate().href()))
            .thenComparing(property -> property.predicate().text(), String.CASE_INSENSITIVE_ORDER));
    return result;
  }

  private static int labelRank(String predicate) {
    for (int i = 0; i < LABELS.size(); i++) {
      if (LABELS.get(i).getURI().equals(predicate)) {
        return i;
      }
    }
    return LABELS.size();
  }

  private static String sortKey(Value value) {
    return value.link() != null
        ? value.link().text().toLowerCase(Locale.ROOT)
        : value.text() != null ? value.text().toLowerCase(Locale.ROOT) : "\uffff";
  }

  private Value value(Node node, Set<Node> seen, int depth) {
    if (node.isURI()) {
      Node label = label(node);
      Link link =
          label == null
              ? new Link(node.getURI(), node.getURI(), null)
              : new Link(node.getURI(), label.getLiteralLexicalForm(), language(label));
      return new Value(link, null, null, null, null);
    }
    if (node.isLiteral()) {
      String datatype = node.getLiteralDatatypeURI();
      boolean plain =
          datatype == null
              || datatype.equals(XSD + "string")
              || datatype.equals(RDF + "langString");
      return new Value(
          null,
          node.getLiteralLexicalForm(),
          language(node),
          plain ? null : shortName(datatype),
          null);
    }
    // A blank node: its own properties, nested, as far as the description goes
    if (depth >= DEPTH || !seen.add(node)) {
      return new Value(null, "…", null, null, null);
    }
    Map<Node, List<Node>> nested = new LinkedHashMap<>();
    graph.find(node, Node.ANY, Node.ANY).forEach(t -> add(nested, t.getPredicate(), t.getObject()));
    return new Value(null, null, null, null, properties(nested, seen, depth + 1));
  }

  /** A predicate or type: by its label, or else by a short name. */
  private Link term(Node node) {
    Node label = label(node);
    return label == null
        ? new Link(node.getURI(), shortName(node.getURI()), null)
        : new Link(node.getURI(), label.getLiteralLexicalForm(), language(label));
  }

  /** The best label of a node in the description, or {@code null} if it has none. */
  private Node label(Node node) {
    Node best = null;
    int bestRank = Integer.MAX_VALUE;
    for (int p = 0; p < LABELS.size(); p++) {
      for (Node literal :
          graph.find(node, LABELS.get(p), Node.ANY).mapWith(Triple::getObject).toList()) {
        if (!literal.isLiteral() || literal.getLiteralLexicalForm().isBlank()) {
          continue;
        }
        int rank = languageRank(literal.getLiteralLanguage()) * LABELS.size() + p;
        if (rank < bestRank) {
          best = literal;
          bestRank = rank;
        }
      }
    }
    return best;
  }

  private int languageRank(String tag) {
    String language = tag.toLowerCase(Locale.ROOT);
    for (int i = 0; i < languages.size(); i++) {
      String preferred = languages.get(i);
      if (preferred.isEmpty()
          ? language.isEmpty()
          : language.equals(preferred) || language.startsWith(preferred + "-")) {
        return i;
      }
    }
    return languages.size();
  }

  private static String language(Node literal) {
    String language = literal.getLiteralLanguage();
    return language.isEmpty() ? null : language;
  }

  private static String shortName(String iri) {
    for (Map.Entry<String, String> prefix : PREFIXES.entrySet()) {
      if (iri.startsWith(prefix.getValue()) && iri.length() > prefix.getValue().length()) {
        return prefix.getKey() + ":" + iri.substring(prefix.getValue().length());
      }
    }
    int end = Math.max(iri.lastIndexOf('#'), iri.lastIndexOf('/'));
    return end >= 0 && end < iri.length() - 1 ? iri.substring(end + 1) : iri;
  }

  /** {@code <} cannot occur in JSON outside a string, and in a string it can be escaped. */
  private static String escape(String json) {
    return json.replace("<", "\\u003c");
  }
}
