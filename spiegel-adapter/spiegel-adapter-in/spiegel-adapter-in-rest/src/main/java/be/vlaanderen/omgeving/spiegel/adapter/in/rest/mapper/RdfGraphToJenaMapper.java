package be.vlaanderen.omgeving.spiegel.adapter.in.rest.mapper;

import java.util.Optional;
import org.apache.commons.rdf.api.BlankNode;
import org.apache.commons.rdf.api.BlankNodeOrIRI;
import org.apache.commons.rdf.api.Graph;
import org.apache.commons.rdf.api.IRI;
import org.apache.commons.rdf.api.Literal;
import org.apache.commons.rdf.api.RDFTerm;
import org.apache.commons.rdf.api.Triple;
import org.apache.jena.datatypes.TypeMapper;
import org.apache.jena.rdf.model.AnonId;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;

/**
 * Maps the Commons RDF {@link Graph} used by the domain model back to a Jena {@link Model}, for use
 * by the REST adapter (e.g. serialisation with Jena RIOT).
 *
 * <p>Each Commons RDF {@link Triple} is translated into a Jena {@link
 * org.apache.jena.rdf.model.Statement}, using Jena's {@link ModelFactory} to create the
 * corresponding {@link Resource}, {@link Property} and {@link RDFNode} terms. Blank nodes are
 * mapped via {@link BlankNode#uniqueReference()} into a Jena {@link AnonId}, so identity is
 * preserved within a single mapped model.
 */
public class RdfGraphToJenaMapper {

  public Model toJenaModel(Graph rdfdescription) {
    Model jenaModel = ModelFactory.createDefaultModel();
    rdfdescription.iterate().forEach(triple -> addTriple(jenaModel, triple));
    return jenaModel;
  }

  private void addTriple(Model jenaModel, Triple triple) {
    jenaModel.add(
        createResource(jenaModel, triple.getSubject()),
        createProperty(jenaModel, triple.getPredicate()),
        createRdfNode(jenaModel, triple.getObject()));
  }

  private Resource createResource(Model jenaModel, BlankNodeOrIRI rdfTerm) {
    if (rdfTerm instanceof IRI iri) {
      return jenaModel.createResource(iri.getIRIString());
    } else if (rdfTerm instanceof BlankNode bnode) {
      return jenaModel.createResource(AnonId.create(bnode.uniqueReference()));
    } else {
      throw new IllegalArgumentException(
          "Unknown BlankNodeOrIRI type: " + rdfTerm.getClass().getName());
    }
  }

  private Property createProperty(Model jenaModel, IRI predicate) {
    return jenaModel.createProperty(predicate.getIRIString());
  }

  /**
   * Maps a Commons RDF {@link RDFTerm} (the object position of a triple) to the corresponding Jena
   * {@link RDFNode}.
   *
   * <p>Under RDF 1.1, every {@link Literal} has a datatype: language-tagged literals are typed as
   * {@code rdf:langString}, and literals without a language tag default to {@code xsd:string} when
   * no other type was assigned. Commons RDF's {@link Literal#getDatatype()} follows this model and
   * never returns {@code null}, so it is safe to call without a {@code null} check in the
   * non-language-tagged branch below.
   *
   * @param jenaModel the Jena model used to create the resulting node
   * @param object the Commons RDF term to map
   * @return the corresponding Jena {@link RDFNode}
   */
  private RDFNode createRdfNode(Model jenaModel, RDFTerm object) {
    if (object instanceof BlankNodeOrIRI blanknodeOrIri) {
      return createResource(jenaModel, blanknodeOrIri);
    } else if (object instanceof Literal literal) {
      Optional<String> languageTag = literal.getLanguageTag();
      IRI datatype = literal.getDatatype();
      return languageTag
          .map(language -> jenaModel.createLiteral(literal.getLexicalForm(), language))
          .orElse(
              jenaModel.createTypedLiteral(
                  literal.getLexicalForm(),
                  TypeMapper.getInstance().getSafeTypeByName(datatype.getIRIString())));
    } else {
      throw new IllegalArgumentException("Unknown RDF term type: " + object.getClass().getName());
    }
  }
}
