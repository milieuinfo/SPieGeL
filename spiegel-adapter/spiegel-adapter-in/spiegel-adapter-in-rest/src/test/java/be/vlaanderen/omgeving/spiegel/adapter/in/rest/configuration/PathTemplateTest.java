package be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PathTemplateTest {

  @Test
  @DisplayName("The variables are listed in order, with or without a pattern")
  void listsVariables() {
    assertThat(PathTemplate.parse("/doc/{concept}/{id:[0-9]{1,4}}/{*rest}").variables())
        .containsExactly("concept", "id", "rest");
    assertThat(PathTemplate.parse("/").variables()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "doc/{id}",
        "/doc/",
        "/doc//{id}",
        "/doc/{id:[0-9}",
        "/doc/{id:(a|b)}",
        "/doc/{name}-{version}",
        "/doc/{id",
        "/doc/{id}/{id}",
        "/doc/{base}",
        "/eli/{*path}/x",
        "/eli/{*path:[a-z]+}",
        "/doc/*",
        "/doc/a%20b"
      })
  @DisplayName("FR-1, ADR 0031: a template that is not valid is refused")
  void refusesInvalidTemplate(String text) {
    assertThatIllegalArgumentException().isThrownBy(() -> PathTemplate.parse(text));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          /x/{a}/c                | /x/b/{z}                | true
          /doc/{a}/{b}            | /doc/{c}/{d}            | true
          /doc/{a:[0-9]+}         | /doc/{b:[a-z]+}         | true
          /eli/{*path}            | /eli/{*other}           | true
          /doc/emissie/{id}       | /doc/{concept}/{id}     | false
          /doc/{a:[0-9]+}/c       | /doc/b/{z}              | false
          /id/{id}                | /ns/{id}                | false
          /doc/{id}               | /doc/{id}/{version}     | false
          /eli/{*path}            | /eli/{a}/{b}            | false
          """)
  @DisplayName("AC-5.6 templates conflict when they overlap and neither is more specific")
  void findsConflicts(String left, String right, boolean conflict) {
    PathTemplate one = PathTemplate.parse(left);
    PathTemplate other = PathTemplate.parse(right);

    assertThat(one.conflictsWith(other)).isEqualTo(conflict);
    assertThat(other.conflictsWith(one)).isEqualTo(conflict);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          /v/{concept}/versie/{id:[0-9]+} | /v/organisatie/{x}/{id}
          /v/{concept}/versie/{id:[0-9]+} | /v/administratie/{x}/{id}
          """)
  @DisplayName("AC-5.6 templates conflict when a format suffix changes which one is more specific")
  void findsConflictsOfSuffixes(String left, String right) {
    PathTemplate one = PathTemplate.parse(left);
    PathTemplate other = PathTemplate.parse(right);

    assertThat(one.conflictsWith(other)).isTrue();
    assertThat(other.conflictsWith(one)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/doc/{id:^[0-9]+$}", "/doc/{id:^a}", "/doc/{id:a$}"})
  @DisplayName("AC-5.4 a pattern with an anchor is refused, because it fails before a suffix")
  void refusesAnchors(String path) {
    assertThatThrownBy(() -> PathTemplate.parse(path))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("covers the whole segment");
  }

  @ParameterizedTest
  @ValueSource(strings = {"/doc/{id:[^.]+}", "/doc/{id:[0-9]+\\$}"})
  @DisplayName("A pattern can use the characters of an anchor in another meaning")
  void acceptsOtherUsesOfAnchors(String path) {
    assertThat(PathTemplate.parse(path).variables()).containsExactly("id");
  }
}
