package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemException;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.problem.ProblemType;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.accept.ContentNegotiationStrategy;
import org.springframework.web.context.request.NativeWebRequest;

/**
 * Lists the RDF formats that a client accepts, the best first: the one of {@code _format}, or else
 * those of {@code Accept}. The client's quality counts first, and SPieGeL's own preference decides
 * between equals (FR-CN-08). Spring's own strategies keep the client's order instead.
 */
final class FormatNegotiation implements ContentNegotiationStrategy {

  private static final String PARAMETER = "_format";

  /** A type before a range of types. Parameters such as {@code profile} do not count. */
  private static final Comparator<MediaType> LEAST_SPECIFIC_FIRST =
      Comparator.<MediaType>comparingInt(
              range -> range.isWildcardType() ? 0 : range.isWildcardSubtype() ? 1 : 2)
          .thenComparingDouble(MediaType::getQualityValue);

  /**
   * @return media types of {@link RdfFormat}; at least one
   * @throws ProblemException if the client accepts none of the formats, or if its request cannot be
   *     read
   */
  @Override
  public List<MediaType> resolveMediaTypes(NativeWebRequest request) {
    String parameter = parameter(request);
    if (parameter != null) {
      return Arrays.stream(RdfFormat.values())
          .filter(format -> format.extension().equals(parameter))
          .findFirst()
          .map(format -> List.of(format.mediaType()))
          .orElseThrow(() -> new ProblemException(ProblemType.NOT_ACCEPTABLE));
    }
    List<MediaType> ranges = accept(request);
    Map<RdfFormat, Double> qualities = new EnumMap<>(RdfFormat.class);
    for (RdfFormat format : RdfFormat.values()) {
      ranges.stream()
          .filter(range -> range.includes(format.mediaType()))
          .max(LEAST_SPECIFIC_FIRST)
          .filter(range -> range.getQualityValue() > 0)
          .ifPresent(range -> qualities.put(format, range.getQualityValue()));
    }
    if (qualities.isEmpty()) {
      throw new ProblemException(ProblemType.NOT_ACCEPTABLE).varyingOnAccept();
    }
    // The map has SPieGeL's order, and sorting keeps that between equals.
    return qualities.entrySet().stream()
        .sorted(Map.Entry.<RdfFormat, Double>comparingByValue().reversed())
        .map(entry -> entry.getKey().mediaType())
        .toList();
  }

  /** The value of {@code _format}, or {@code null} if a request has none. */
  static String parameter(NativeWebRequest request) {
    try {
      return request.getParameter(PARAMETER);
    } catch (IllegalStateException e) {
      // Tomcat cannot read the query string.
      throw new ProblemException(ProblemType.INVALID_REQUEST);
    }
  }

  private static List<MediaType> accept(NativeWebRequest request) {
    String[] headers = request.getHeaderValues(HttpHeaders.ACCEPT);
    try {
      List<MediaType> ranges =
          headers == null ? List.of() : MediaType.parseMediaTypes(Arrays.asList(headers));
      return ranges.isEmpty() ? List.of(MediaType.ALL) : ranges;
    } catch (IllegalArgumentException e) {
      throw new ProblemException(ProblemType.INVALID_REQUEST);
    }
  }
}
