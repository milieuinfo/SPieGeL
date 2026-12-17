package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * The paths that an endpoint answers, such as <code>/doc/{concept}/{id:[0-9]+}</code>. It is a
 * Spring {@link PathPattern} with one restriction: a variable takes a whole path segment (ADR
 * 0031).
 */
public final class PathTemplate {

  private static final Pattern LITERAL = Pattern.compile("[A-Za-z0-9._~!$&'()+,=:@-]+");
  private static final Pattern VARIABLE =
      Pattern.compile("\\{(?<rest>\\*)?(?<name>[A-Za-z][A-Za-z0-9_]*)(?::(?<pattern>.+))?}");

  private final String text;
  private final List<Segment> segments;
  private final PathPattern pathPattern;

  private PathTemplate(String text, List<Segment> segments, PathPattern pathPattern) {
    this.text = text;
    this.segments = List.copyOf(segments);
    this.pathPattern = pathPattern;
  }

  /**
   * Reads a template.
   *
   * @throws IllegalArgumentException if the template is not valid, with a message that says why
   */
  public static PathTemplate parse(String text) {
    if (!text.startsWith("/")) {
      throw new IllegalArgumentException("the path '" + text + "' does not start with '/'");
    }
    List<Segment> segments = new ArrayList<>();
    if (text.length() > 1) {
      for (String segment : text.substring(1).split("/", -1)) {
        segments.add(parseSegment(text, segment));
      }
    }
    Set<String> names = new LinkedHashSet<>();
    for (int i = 0; i < segments.size(); i++) {
      if (segments.get(i) instanceof Segment.Rest && i < segments.size() - 1) {
        throw new IllegalArgumentException(
            "in '" + text + "', a variable for several segments is not at the end");
      }
      String name = segments.get(i).variable();
      if (name != null && !names.add(name)) {
        throw new IllegalArgumentException(
            "the variable '" + name + "' appears twice in '" + text + "'");
      }
    }
    return new PathTemplate(text, segments, PathPatternParser.defaultInstance.parse(text));
  }

  private static Segment parseSegment(String text, String segment) {
    if (LITERAL.matcher(segment).matches()) {
      return new Segment.Literal(segment);
    }
    Matcher matcher = VARIABLE.matcher(segment);
    if (!matcher.matches()) {
      throw new IllegalArgumentException(
          "the segment '"
              + segment
              + "' of '"
              + text
              + "' is neither plain text nor one {variable}");
    }
    String name = matcher.group("name");
    if (UriTemplate.BASE.equals(name)) {
      throw new IllegalArgumentException(
          "the variable name '" + name + "' in '" + text + "' is reserved");
    }
    String pattern = matcher.group("pattern");
    if (matcher.group("rest") != null) {
      if (pattern != null) {
        throw new IllegalArgumentException(
            "in '" + text + "', a variable for several segments cannot have a pattern");
      }
      return new Segment.Rest(name);
    }
    return new Segment.Variable(name, pattern == null ? null : compile(text, pattern));
  }

  private static Pattern compile(String text, String pattern) {
    Pattern compiled;
    try {
      compiled = Pattern.compile(pattern);
    } catch (PatternSyntaxException e) {
      throw new IllegalArgumentException(
          "the pattern '" + pattern + "' in '" + text + "' does not compile: " + e.getDescription(),
          e);
    }
    // Spring gives up on a capturing group while it handles a request, not when it starts.
    if (compiled.matcher("").groupCount() > 0) {
      throw new IllegalArgumentException(
          "the pattern '" + pattern + "' in '" + text + "' has a capturing group; use (?:…)");
    }
    // Such a pattern would never match in the routes with a format suffix.
    if (pattern.startsWith("^") || pattern.matches("(?s).*(?<!\\\\)(?:\\\\\\\\)*\\$")) {
      throw new IllegalArgumentException(
          "the pattern '"
              + pattern
              + "' in '"
              + text
              + "' has '^' or '$'; a pattern always covers the whole segment");
    }
    return compiled;
  }

  /** The names of the variables, in the order in which they appear. */
  public Set<String> variables() {
    Set<String> names = new LinkedHashSet<>();
    for (Segment segment : segments) {
      if (segment.variable() != null) {
        names.add(segment.variable());
      }
    }
    return names;
  }

  /** Whether the template ends in a variable for several segments, such as <code>{*path}</code>. */
  public boolean endsInSeveralSegments() {
    return !segments.isEmpty() && segments.getLast() instanceof Segment.Rest;
  }

  /**
   * The values of the variables in a path, exactly as they are in that path. A value for several
   * segments has no slash in front.
   *
   * @param path a path that this template matches
   */
  public Map<String, String> read(String path) {
    String[] values = path.substring(1).split("/", -1);
    Map<String, String> variables = new LinkedHashMap<>();
    for (int i = 0; i < segments.size(); i++) {
      Segment segment = segments.get(i);
      if (segment instanceof Segment.Rest rest) {
        String[] remaining =
            i < values.length ? Arrays.copyOfRange(values, i, values.length) : new String[0];
        variables.put(rest.variable(), String.join("/", remaining));
      } else if (segment.variable() != null) {
        variables.put(segment.variable(), values[i]);
      }
    }
    return variables;
  }

  /**
   * Whether a path may exist that both templates match while neither is more specific, or not the
   * same one with and without a format suffix. The check is cautious: two variables are taken to
   * overlap, whatever their patterns.
   */
  public boolean conflictsWith(PathTemplate other) {
    if (!overlaps(other)) {
      return false;
    }
    int order = compare(pathPattern, other.pathPattern);
    if (order == 0 || endsInSeveralSegments() || other.endsInSeveralSegments()) {
      return order == 0;
    }
    // Spring counts the length of a variable's pattern only if something follows the variable.
    return order != compare(withSuffix(), other.withSuffix());
  }

  private static int compare(PathPattern left, PathPattern right) {
    return Integer.signum(PathPattern.SPECIFICITY_COMPARATOR.compare(left, right));
  }

  /** Every suffix has the same effect on the order, so one stands for all. */
  private PathPattern withSuffix() {
    return PathPatternParser.defaultInstance.parse(text + ".ttl");
  }

  private boolean overlaps(PathTemplate other) {
    int shortest = Math.min(segments.size(), other.segments.size());
    for (int i = 0; i < shortest; i++) {
      Segment left = segments.get(i);
      Segment right = other.segments.get(i);
      if (left instanceof Segment.Rest || right instanceof Segment.Rest) {
        return true;
      }
      if (!left.overlaps(right)) {
        return false;
      }
    }
    return segments.size() == other.segments.size()
        || longest(other).get(shortest) instanceof Segment.Rest;
  }

  private List<Segment> longest(PathTemplate other) {
    return segments.size() > other.segments.size() ? segments : other.segments;
  }

  @Override
  public String toString() {
    return text;
  }

  private sealed interface Segment {

    /** The name of the variable, or {@code null} for plain text. */
    default String variable() {
      return null;
    }

    private boolean overlaps(Segment other) {
      if (this instanceof Literal left && other instanceof Literal right) {
        return left.text.equals(right.text);
      }
      if (this instanceof Literal literal && other instanceof Variable variable) {
        return variable.accepts(literal.text);
      }
      if (this instanceof Variable variable && other instanceof Literal literal) {
        return variable.accepts(literal.text);
      }
      return true;
    }

    record Literal(String text) implements Segment {}

    record Variable(String variable, Pattern pattern) implements Segment {

      private boolean accepts(String value) {
        return pattern == null || pattern.matcher(value).matches();
      }
    }

    record Rest(String variable) implements Segment {}
  }
}
