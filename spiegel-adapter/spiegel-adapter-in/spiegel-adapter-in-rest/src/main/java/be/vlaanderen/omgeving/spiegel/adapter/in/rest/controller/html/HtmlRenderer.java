package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller.html;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/** Writes the HTML page of a description with the template {@code resource.html} (spike). */
public final class HtmlRenderer {

  private final ITemplateEngine templates;

  public HtmlRenderer(ITemplateEngine templates) {
    this.templates = templates;
  }

  public byte[] render(ResourcePage page) {
    Context context = new Context(Locale.UK, Map.of("page", page));
    return templates.process("resource", context).getBytes(StandardCharsets.UTF_8);
  }
}
