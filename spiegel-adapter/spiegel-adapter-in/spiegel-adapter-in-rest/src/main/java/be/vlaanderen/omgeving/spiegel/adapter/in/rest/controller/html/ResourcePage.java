package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html;

import java.util.List;

/**
 * What the HTML page of a description shows, ready for the template (spike of ADR 0027).
 *
 * @param iri the IRI of the resource
 * @param site the public address of the domain
 * @param title the label of the resource, or its IRI
 * @param types the types of the resource
 * @param blocks the presentation blocks, in their order on the page
 * @param alternates the description in the RDF formats
 * @param jsonLd the description as JSON-LD, safe to put in a {@code script} element
 */
public record ResourcePage(
    String iri,
    String site,
    Text title,
    List<Link> types,
    List<Block> blocks,
    List<Alternate> alternates,
    String jsonLd) {

  /** A text, with its language tag, or {@code null} if it has none. */
  public record Text(String text, String language) {}

  /** A link to an IRI, shown by its label or a short name. */
  public record Link(String href, String text, String language) {}

  /** A presentation block, such as the labels or the outgoing relations. */
  public record Block(String title, boolean open, List<Property> properties) {}

  /** The values of one predicate. */
  public record Property(Link predicate, List<Value> values) {}

  /**
   * One value: an IRI ({@code link}), a literal ({@code text}) or a blank node ({@code nested}).
   *
   * @param datatype the short name of the datatype, or {@code null} for a plain string
   */
  public record Value(
      Link link, String text, String language, String datatype, List<Property> nested) {}

  /** The description in another format. */
  public record Alternate(String href, String type, String label) {}
}
