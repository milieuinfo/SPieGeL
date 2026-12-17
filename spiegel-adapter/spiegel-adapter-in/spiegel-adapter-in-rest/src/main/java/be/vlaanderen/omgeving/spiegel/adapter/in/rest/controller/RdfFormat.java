package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import org.apache.jena.riot.RDFFormat;
import org.springframework.http.MediaType;

/**
 * The formats in which SPieGeL describes a resource, in its order of preference (FR-3, FR-CN-08).
 * HTML is first, so that a browser, and a client that accepts anything, gets a page (spike).
 */
enum RdfFormat {
  // Not RDF, and written by HtmlRenderer instead of Jena
  HTML("html", "text/html", "HTML", null),
  TURTLE("ttl", "text/turtle", "Turtle", RDFFormat.TURTLE_PRETTY),
  JSON_LD("jsonld", "application/ld+json", "JSON-LD", RDFFormat.JSONLD),
  N_TRIPLES("nt", "application/n-triples", "N-Triples", RDFFormat.NTRIPLES),
  // Plain, because the pretty writer is slow for a large description
  RDF_XML("rdf", "application/rdf+xml", "RDF/XML", RDFFormat.RDFXML_PLAIN),
  RDF_JSON("rj", "application/rdf+json", "RDF/JSON", RDFFormat.RDFJSON);

  private final String extension;
  private final MediaType mediaType;
  private final String label;
  private final RDFFormat writer;

  RdfFormat(String extension, String mediaType, String label, RDFFormat writer) {
    this.extension = extension;
    this.mediaType = MediaType.parseMediaType(mediaType);
    this.label = label;
    this.writer = writer;
  }

  /** The name of the format for people, such as {@code Turtle}. */
  String label() {
    return label;
  }

  /** The format of a media type that {@link FormatNegotiation} has chosen. */
  static RdfFormat of(MediaType mediaType) {
    for (RdfFormat format : values()) {
      if (format.mediaType.equals(mediaType)) {
        return format;
      }
    }
    throw new IllegalArgumentException("No RDF format for " + mediaType);
  }

  /** The value of {@code _format} for this format, such as {@code ttl}. */
  String extension() {
    return extension;
  }

  /** What a URL ends in to ask for this format, such as {@code .ttl}. */
  String suffix() {
    return "." + extension;
  }

  MediaType mediaType() {
    return mediaType;
  }

  /** The format for Jena's writer, or {@code null} for {@link #HTML}. */
  RDFFormat writer() {
    return writer;
  }
}
