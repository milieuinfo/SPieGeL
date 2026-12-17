package be.vlaanderen.omgeving.spiegel.adapter.in.rest.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import be.vlaanderen.omgeving.spiegel.model.SpResource;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ResourceMapperTest {

  @ParameterizedTest
  @CsvSource({
    "https://data.example/id/emissie/5, https://data.example, /id/emissie, 5",
    "https://data.example/ns/cbb, https://data.example, /ns, cbb",
    "https://data.example/eli/besluit/2026/1, https://data.example, /eli/besluit/2026, 1",
    "https://other.example/emissie/5#id, https://other.example, /emissie, 5#id",
    "https://other.example/5#a/b, https://other.example, '', 5#a/b",
    "http://localhost:8080/find?uri=a/b, http://localhost:8080, '', find?uri=a/b",
  })
  @DisplayName("ADR 0031, decision 11: a URI is split so that its parts make up the same URI")
  void splitsUri(String uri, String namespace, String pad, String localid) {
    SpResource resource = ResourceMapper.toResource(uri, "https://x/doc", Map.of(), "endpoint");

    assertThat(resource)
        .extracting(SpResource::namespace, SpResource::pad, SpResource::localid, SpResource::uri)
        .containsExactly(namespace, pad, localid, uri);
  }
}
