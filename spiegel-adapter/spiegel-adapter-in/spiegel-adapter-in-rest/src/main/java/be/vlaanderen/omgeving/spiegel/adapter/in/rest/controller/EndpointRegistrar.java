package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration.Document;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.EndpointConfiguration.Redirect;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.RestAdapterConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.configuration.TenantConfiguration;
import be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html.HtmlRenderer;
import be.vlaanderen.omgeving.spiegel.application.port.in.GetResourceUseCase;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.thymeleaf.ITemplateEngine;

/** Registers the configured endpoints as Spring MVC routes at start-up (ADR 0031, decision 8). */
@Component
class EndpointRegistrar implements SmartInitializingSingleton {

  private static final Method REDIRECT =
      ClassUtils.getMethod(RedirectController.class, "redirect", HttpServletRequest.class);

  private static final Method DESCRIBE =
      ClassUtils.getMethod(DocumentController.class, "describe", ServletWebRequest.class);

  private final RestAdapterConfiguration configuration;
  private final GetResourceUseCase getResource;
  private final RequestMappingHandlerMapping mapping;
  private final HtmlRenderer html;

  EndpointRegistrar(
      RestAdapterConfiguration configuration,
      GetResourceUseCase getResource,
      @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping,
      ITemplateEngine templates) {
    this.configuration = configuration;
    this.getResource = getResource;
    this.mapping = mapping;
    this.html = new HtmlRenderer(templates);
  }

  @Override
  public void afterSingletonsInstantiated() {
    for (TenantConfiguration tenant : configuration.tenants()) {
      for (EndpointConfiguration endpoint : tenant.endpoints()) {
        register(tenant, endpoint);
      }
    }
  }

  private void register(TenantConfiguration tenant, EndpointConfiguration endpoint) {
    switch (endpoint) {
      case Redirect redirect -> {
        for (EndpointRoute route : routes(tenant, redirect)) {
          register(route, new RedirectController(route, redirect.location()), REDIRECT);
        }
      }
      case Document document -> {
        for (EndpointRoute route : routes(tenant, document)) {
          register(route, new DocumentController(route, document, getResource, html), DESCRIBE);
        }
      }
    }
  }

  /**
   * Registers a route for every method, because the controller refuses the wrong ones itself.
   * Spring answers {@code OPTIONS} on its own, unless a route names it.
   */
  private void register(EndpointRoute route, Object controller, Method method) {
    RequestMappingInfo info =
        RequestMappingInfo.paths(route.pattern())
            .customCondition(new TenantCondition(route.tenant().name(), configuration.tenants()))
            .options(mapping.getBuilderConfiguration())
            .build();
    mapping.registerMapping(info, controller, method);
    mapping.registerMapping(
        info.mutate().methods(RequestMethod.OPTIONS).build(), controller, method);
  }

  /** The route without a suffix, and one per format where Spring allows a suffix in the pattern. */
  private static List<EndpointRoute> routes(
      TenantConfiguration tenant, EndpointConfiguration endpoint) {
    List<EndpointRoute> routes = new ArrayList<>();
    routes.add(new EndpointRoute(tenant, endpoint.path(), null));
    if (!endpoint.path().endsInSeveralSegments()) {
      for (RdfFormat format : RdfFormat.values()) {
        routes.add(new EndpointRoute(tenant, endpoint.path(), format));
      }
    }
    return routes;
  }
}
