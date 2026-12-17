package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.configuration;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The queries with which an endpoint describes a resource, per profile. They are templates in which
 * {@code ?resource} stands for the resource, and they define what the description holds (ADR 0032).
 *
 * @param byProfile the queries by the name of the profile
 */
public record DescriptionQueries(Map<String, List<String>> byProfile) {

  /** The profile of an endpoint that configures none. */
  public static final String DEFAULT_PROFILE = "default";

  /** The queries that SPieGeL ships for {@link #DEFAULT_PROFILE}. */
  public static final List<String> SHIPPED = List.of(read("default-description.rq"));

  public DescriptionQueries {
    byProfile =
        byProfile.entrySet().stream()
            .collect(
                Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> List.copyOf(e.getValue())));
  }

  private static String read(String file) {
    try (InputStream in = DescriptionQueries.class.getResourceAsStream(file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
