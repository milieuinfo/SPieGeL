package be.vlaanderen.omgeving.spiegel.adapter.in.rest.controller;

import java.io.IOException;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;

/** */
public class JenaModelHttpMessageConverter extends AbstractHttpMessageConverter<Model> {
  private static final MediaType TURTLE = MediaType.parseMediaType("text/turtle");

  private static final MediaType RDF_XML = MediaType.parseMediaType("application/rdf+xml");

  public JenaModelHttpMessageConverter() {
    super(TURTLE, RDF_XML);
  }

  @Override
  protected boolean supports(Class<?> clazz) {
    return Model.class.isAssignableFrom(clazz);
  }

  @Override
  protected Model readInternal(Class<? extends Model> clazz, HttpInputMessage inputMessage)
      throws IOException, HttpMessageNotReadableException {
    return null;
  }

  @Override
  protected void writeInternal(Model model, HttpOutputMessage outputMessage)
      throws IOException, HttpMessageNotWritableException {
    MediaType contentType = outputMessage.getHeaders().getContentType();

    Lang lang = getLang(contentType);

    RDFDataMgr.write(outputMessage.getBody(), model, lang);
  }

  private Lang getLang(MediaType mediaType) {

    if (mediaType == null) {
      return Lang.TURTLE;
    }

    if (mediaType.isCompatibleWith(TURTLE)) {
      return Lang.TURTLE;
    }

    if (mediaType.isCompatibleWith(RDF_XML)) {
      return Lang.RDFXML;
    }

    throw new HttpMessageNotWritableException("Unsupported RDF media type: " + mediaType);
  }
}
