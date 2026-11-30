package be.vlaanderen.omgeving.spiegel.adapter.out.sparqlendpoint.mapper;

import org.apache.commons.rdf.api.BlankNodeOrIRI;
import org.apache.commons.rdf.api.Graph;
import org.apache.commons.rdf.api.IRI;
import org.apache.commons.rdf.api.Literal;
import org.apache.commons.rdf.api.RDF;
import org.apache.commons.rdf.api.RDFTerm;
import org.apache.commons.rdf.simple.SimpleRDF;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;

/**
 * Maps Jena models to the Commons RDF {@link Graph} used by the domain model.
 * <p>
 * Each statement of the Jena {@link Model} is translated into a Commons RDF {@link org.apache.commons.rdf.api.Triple},
 * using an {@link org.apache.commons.rdf.simple.SimpleRDF} factory to create the corresponding
 * {@link org.apache.commons.rdf.api.BlankNodeOrIRI}, {@link IRI} and {@link Literal} terms. Blank nodes
 * are mapped via their Jena anonymous id, so identity is preserved within a single mapped model.
 */
public class JenaModelMapper {

    private final RDF rdfFactory = new SimpleRDF();

    /**
     * Maps the description of a resource to the domain model.
     *
     * @param model the rdf description
     * @return the Graph
     */
    public Graph toRdfGraph(Model model) {
        Graph graph = rdfFactory.createGraph();
        model.listStatements().forEachRemaining(statement -> addStatement(graph, statement));
        return graph;
    }

    private void addStatement(Graph graph, Statement statement) {
        BlankNodeOrIRI subject = createSubject(statement.getSubject());
        IRI predicate = rdfFactory.createIRI(statement.getPredicate().getURI());
        RDFTerm object = createObject(statement.getObject());
        graph.add(subject, predicate, object);
    }

    private BlankNodeOrIRI createSubject(Resource resource) {
        if (resource.isAnon()) {
            return rdfFactory.createBlankNode(resource.getId().getLabelString());
        }
        return rdfFactory.createIRI(resource.getURI());
    }

    private RDFTerm createObject(RDFNode node) {
        if (node.isLiteral()) {
            return createLiteral(node.asLiteral());
        }
        else if (node.isResource()) {
            return createSubject(node.asResource());
        }
        else {
            throw new IllegalArgumentException("Unknown RDFNode type: " + node.getClass().getName());
        }
    }

    /**
     * Maps a Jena literal to a Commons RDF literal.
     * <p>
     * Under RDF 1.1, every literal has a datatype: language-tagged literals are typed as
     * {@code rdf:langString}, and literals without a language tag default to {@code xsd:string}
     * when no other type was assigned. Jena's {@link org.apache.jena.rdf.model.Literal#getDatatypeURI()}
     * follows this model, so it is safe to call without a {@code null} check here as long as the
     * literal originates from a well-formed {@link Model} (e.g. parsed RDF or built via the
     * standard Jena factory methods).
     *
     * @param literal the Jena literal
     * @return the corresponding Commons RDF literal
     */
    private Literal createLiteral(org.apache.jena.rdf.model.Literal literal) {
        String language = literal.getLanguage();
        if (language != null && !language.isEmpty()) {
            return rdfFactory.createLiteral(literal.getLexicalForm(), language);
        }
        IRI datatype = rdfFactory.createIRI(literal.getDatatypeURI());
        return rdfFactory.createLiteral(literal.getLexicalForm(), datatype);
    }
}