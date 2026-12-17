package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the stylesheet and the map of the HTML pages at {@code /_spiegel/}. Spring Boot's own
 * static resources stay off ({@code spring.web.resources.add-mappings}), so that nothing else on
 * the classpath is served (spike).
 */
@Configuration(proxyBeanMethods = false)
class AssetConfiguration implements WebMvcConfigurer {

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/_spiegel/**")
        .addResourceLocations("classpath:/static/_spiegel/")
        .setCacheControl(CacheControl.maxAge(Duration.ofHours(1)));
    registry
        .addResourceHandler("/_spiegel/leaflet/**")
        .addResourceLocations("classpath:/META-INF/resources/webjars/leaflet/1.9.4/dist/")
        .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)));
  }
}
