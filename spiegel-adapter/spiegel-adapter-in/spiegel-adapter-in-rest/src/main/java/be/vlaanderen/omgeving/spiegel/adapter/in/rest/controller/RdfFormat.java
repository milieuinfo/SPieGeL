package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

/** The RDF formats in which SPieGeL describes a resource. */
enum RdfFormat {
  TURTLE("ttl"),
  JSON_LD("jsonld"),
  N_TRIPLES("nt"),
  RDF_XML("rdf"),
  RDF_JSON("rj");

  private final String suffix;

  RdfFormat(String extension) {
    this.suffix = "." + extension;
  }

  /** What a URL ends in to ask for this format, such as {@code .ttl}. */
  String suffix() {
    return suffix;
  }
}
