package be.vlaanderen.omgeving.spiegel.model;

import java.util.Map;
import java.util.Objects;

/**
 * A structured identifier of a resource published by SPieGeL, and of the document that describes
 * it.
 *
 * <p>{@code namespace}, {@code pad} and {@code localid} together are the URI of the resource,
 * whatever the URI policy of its publisher is. The core knows no URI templates and no
 * configuration: the inbound adapter creates this record from a request, and an outbound adapter
 * finds the configuration for it with {@link #endpoint()} (ADR 0031, decision 11).
 *
 * <p>The name {@code SpResource} avoids import conflicts with the {@code Resource} classes from
 * Spring and Jena.
 *
 * @param namespace the scheme and host of the URI, such as {@code https://data.example}
 * @param pad the path of the URI up to its last slash, such as {@code /id/emissie}; may be empty
 * @param localid what follows the last slash of the path, with the query and fragment if any
 * @param documentUri the URI of the document that describes the resource, without a format suffix
 * @param variables the values that the inbound adapter read from the request, by name and still
 *     percent-encoded; may be empty
 * @param endpoint the key of the endpoint that describes the resource. The core passes it on
 *     without interpreting it
 */
public record SpResource(
    String namespace,
    String pad,
    String localid,
    String documentUri,
    Map<String, String> variables,
    String endpoint) {

  public SpResource {
    Objects.requireNonNull(namespace, "namespace");
    Objects.requireNonNull(pad, "pad");
    Objects.requireNonNull(localid, "localid");
    Objects.requireNonNull(documentUri, "documentUri");
    Objects.requireNonNull(endpoint, "endpoint");
    variables = Map.copyOf(variables);
  }

  /** The URI of the resource. */
  public String uri() {
    return namespace + pad + "/" + localid;
  }
}
