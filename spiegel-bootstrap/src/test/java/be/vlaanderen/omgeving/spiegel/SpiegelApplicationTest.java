package be.vlaanderen.omgeving.spiegel;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SpiegelApplicationTest {

  @Test
  void contextLoads() {
    // Fails if the application context cannot start.
  }
}
