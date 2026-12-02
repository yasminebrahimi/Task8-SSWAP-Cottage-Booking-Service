package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFList;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

/**
 * Extracts the remote service's terms from its RDG / RRG and ontology:
 * <ul>
 *   <li>input terms: properties of the sswap:Subject (request) - found on the RDG
 *       subject itself or in the ontology via rdfs:domain;</li>
 *   <li>output terms: properties (and 2-step property paths) of the suggestion
 *       nodes reachable from the sswap:Object in the RRG.</li>
 * </ul>
 */
public final class VocabularyCollector {

    public static final String SSWAP_NS = "http://sswapmeet.sswap.info/sswap/";
    public static final String SSWAP_SUBJECT = SSWAP_NS + "Subject";
    public static final String SSWAP_OBJECT = SSWAP_NS + "Object";
    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    private VocabularyCollector() {
    }

    // ------------------------------------------------------------------
    // Input (request) side
    // ------------------------------------------------------------------

    /** The single sswap:Subject of an RDG/RIG/RRG. */
    public static Resource subject(Model graph) {
        List<Resource> subjects = graph.listResourcesWithProperty(RDF.type,
                graph.createResource(SSWAP_SUBJECT)).toList();
        if (subjects.size() != 1) {
            throw new IllegalArgumentException("The RDG must describe exactly one sswap:Subject.");
        }
        return subjects.get(0);
    }

    /** rdf:types of a node except the sswap ones. */
    public static List<String> domainTypes(Resource node) {
        List<String> types = new ArrayList<>();
        for (Statement st : node.listProperties(RDF.type).toList()) {
            if (st.getObject().isURIResource()) {
                String uri = st.getObject().asResource().getURI();
                if (!uri.startsWith(SSWAP_NS)) {
                    types.add(uri);
                }
            }
        }
        return types;
    }

    public static List<RemoteTerm> inputTerms(Model rdg, Model ontology) {
        Resource subject = subject(rdg);
        Map<String, RemoteTerm> terms = new LinkedHashMap<>();

        // 1) properties written directly on the RDG subject (our own RDG style)
        for (Statement st : subject.listProperties().toList()) {
            String p = st.getPredicate().getURI();
            if (isStructural(p)) {
                continue;
            }
            terms.put(p, new RemoteTerm(List.of(p), label(ontology, p),
                    kindOf(st.getObject(), ontology, p), datatypeOf(st.getObject(), ontology, p)));
        }

        // 2) properties whose rdfs:domain is the request class (RDG without property templates)
        Set<String> requestTypes = new LinkedHashSet<>(domainTypes(subject));
        for (String p : propertiesWithDomain(ontology, requestTypes)) {
            if (isStructural(p)) {
                continue;
            }
            RemoteTerm existing = terms.get(p);
            RemoteTerm fromOntology = new RemoteTerm(List.of(p), label(ontology, p),
                    kindFromRange(ontology, p), rangeDatatype(ontology, p));
            if (existing == null || existing.kind() == TermKind.UNKNOWN) {
                terms.put(p, fromOntology);
            }
        }
        return new ArrayList<>(terms.values());
    }

    // ------------------------------------------------------------------
    // Output (response) side
    // ------------------------------------------------------------------

    /** Output terms for one candidate anchor ("" = the sswap:Object itself). */
    public record OutputVocabulary(String anchor, List<RemoteTerm> terms) {
    }

    /** All sswap:Object nodes of the RRG. */
    public static List<Resource> objects(Model rrg) {
        return rrg.listResourcesWithProperty(RDF.type, rrg.createResource(SSWAP_OBJECT)).toList();
    }

    /** Suggestion nodes for an anchor. */
    public static List<Resource> suggestionNodes(Model rrg, String anchor) {
        List<Resource> nodes = new ArrayList<>();
        for (Resource object : objects(rrg)) {
            if (anchor == null || anchor.isEmpty()) {
                nodes.add(object);
            } else {
                for (Statement st : object.listProperties(rrg.createProperty(anchor)).toList()) {
                    if (st.getObject().isResource()) {
                        nodes.add(st.getObject().asResource());
                    }
                }
            }
        }
        return nodes;
    }

    /** Candidate anchors: "" plus every resource-valued property of a sswap:Object whose values have data. */
    public static List<String> anchorCandidates(Model rrg) {
        Set<String> anchors = new LinkedHashSet<>();
        anchors.add("");
        for (Resource object : objects(rrg)) {
            for (Statement st : object.listProperties().toList()) {
                String p = st.getPredicate().getURI();
                if (isStructural(p) || !st.getObject().isResource()) {
                    continue;
                }
                Resource target = st.getObject().asResource();
                if (dataPropertyCount(target) >= 2) {
                    anchors.add(p);
                }
            }
        }
        return new ArrayList<>(anchors);
    }

    public static OutputVocabulary outputTerms(Model rrg, Model ontology, String anchor) {
        Map<String, RemoteTerm> terms = new LinkedHashMap<>();
        List<Resource> nodes = suggestionNodes(rrg, anchor);
        Set<String> nodeTypes = new LinkedHashSet<>();

        for (Resource node : nodes) {
            nodeTypes.addAll(domainTypes(node));
            for (Statement st : node.listProperties().toList()) {
                String p = st.getPredicate().getURI();
                if (isStructural(p)) {
                    continue;
                }
                terms.putIfAbsent(p, new RemoteTerm(List.of(p), label(ontology, p),
                        kindOf(st.getObject(), ontology, p), datatypeOf(st.getObject(), ontology, p)));
                // one more step, e.g. suggestedCottage / address
                if (st.getObject().isResource()) {
                    Resource target = st.getObject().asResource();
                    for (Statement inner : target.listProperties().toList()) {
                        String q = inner.getPredicate().getURI();
                        if (isStructural(q)) {
                            continue;
                        }
                        String key = p + " / " + q;
                        terms.putIfAbsent(key, new RemoteTerm(List.of(p, q), label(ontology, q),
                                kindOf(inner.getObject(), ontology, q), datatypeOf(inner.getObject(), ontology, q)));
                    }
                }
            }
        }

        // ontology knowledge: properties of the node class, and of the range of its object properties
        for (String p : propertiesWithDomain(ontology, nodeTypes)) {
            if (isStructural(p)) {
                continue;
            }
            terms.putIfAbsent(p, new RemoteTerm(List.of(p), label(ontology, p),
                    kindFromRange(ontology, p), rangeDatatype(ontology, p), false));
            Set<String> ranges = rangeClasses(ontology, p);
            for (String q : propertiesWithDomain(ontology, ranges)) {
                if (isStructural(q)) {
                    continue;
                }
                terms.putIfAbsent(p + " / " + q, new RemoteTerm(List.of(p, q), label(ontology, q),
                        kindFromRange(ontology, q), rangeDatatype(ontology, q), false));
            }
        }
        return new OutputVocabulary(anchor == null ? "" : anchor, new ArrayList<>(terms.values()));
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    static boolean isStructural(String propertyUri) {
        return propertyUri == null
                || propertyUri.startsWith(SSWAP_NS)
                || propertyUri.equals(RDF.type.getURI())
                || propertyUri.startsWith(RDFS.getURI())
                || propertyUri.startsWith(OWL.getURI());
    }

    private static int dataPropertyCount(Resource node) {
        int count = 0;
        for (Statement st : node.listProperties().toList()) {
            if (!isStructural(st.getPredicate().getURI())) {
                count++;
            }
        }
        return count;
    }

    /** Properties whose rdfs:domain is one of the classes (also inside owl:unionOf). */
    static List<String> propertiesWithDomain(Model ontology, Set<String> classes) {
        List<String> result = new ArrayList<>();
        if (classes.isEmpty()) {
            return result;
        }
        for (Statement st : ontology.listStatements(null, RDFS.domain, (RDFNode) null).toList()) {
            if (!st.getSubject().isURIResource()) {
                continue;
            }
            if (domainMatches(st.getObject(), classes)) {
                String p = st.getSubject().getURI();
                if (!result.contains(p)) {
                    result.add(p);
                }
            }
        }
        return result;
    }

    private static boolean domainMatches(RDFNode domain, Set<String> classes) {
        if (domain.isURIResource()) {
            return classes.contains(domain.asResource().getURI());
        }
        if (domain.isResource()) {
            Resource union = domain.asResource().getPropertyResourceValue(OWL.unionOf);
            if (union != null && union.canAs(RDFList.class)) {
                for (RDFNode member : union.as(RDFList.class).asJavaList()) {
                    if (member.isURIResource() && classes.contains(member.asResource().getURI())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Set<String> rangeClasses(Model ontology, String p) {
        Set<String> result = new LinkedHashSet<>();
        for (Statement st : ontology.listStatements(ontology.createResource(p), RDFS.range, (RDFNode) null).toList()) {
            if (st.getObject().isURIResource() && !st.getObject().asResource().getURI().startsWith(XSD)) {
                result.add(st.getObject().asResource().getURI());
            }
        }
        return result;
    }

    private static String rangeDatatype(Model ontology, String p) {
        for (Statement st : ontology.listStatements(ontology.createResource(p), RDFS.range, (RDFNode) null).toList()) {
            if (st.getObject().isURIResource() && st.getObject().asResource().getURI().startsWith(XSD)) {
                return st.getObject().asResource().getURI();
            }
        }
        return null;
    }

    private static TermKind kindFromRange(Model ontology, String p) {
        String dt = rangeDatatype(ontology, p);
        if (dt != null) {
            return TermKind.fromDatatype(dt);
        }
        if (!rangeClasses(ontology, p).isEmpty()
                || ontology.contains(ontology.createResource(p), RDF.type, OWL.ObjectProperty)) {
            return TermKind.RESOURCE;
        }
        return TermKind.UNKNOWN;
    }

    private static TermKind kindOf(RDFNode value, Model ontology, String p) {
        if (value.isResource()) {
            // e.g. an image URL written as <https://...> although the range is xsd:anyURI
            if (value.isURIResource() && kindFromRange(ontology, p) == TermKind.URI) {
                return TermKind.URI;
            }
            return TermKind.RESOURCE;
        }
        String dt = value.asLiteral().getDatatypeURI();
        TermKind fromValue = TermKind.fromDatatype(dt == null ? XSD + "string" : dt);
        // a plain string in the data but a more precise range in the ontology (e.g. anyURI)
        if (fromValue == TermKind.TEXT) {
            TermKind fromOntology = kindFromRange(ontology, p);
            if (fromOntology != TermKind.UNKNOWN && fromOntology != TermKind.RESOURCE) {
                return fromOntology;
            }
        }
        return fromValue;
    }

    private static String datatypeOf(RDFNode value, Model ontology, String p) {
        if (value.isLiteral()) {
            String dt = value.asLiteral().getDatatypeURI();
            if (dt != null && !dt.endsWith("#string") && !dt.endsWith("#langString")) {
                return dt;
            }
        }
        return rangeDatatype(ontology, p);
    }

    private static String label(Model ontology, String uri) {
        Statement st = ontology.createResource(uri).getProperty(RDFS.label);
        return st != null && st.getObject().isLiteral() ? st.getObject().asLiteral().getLexicalForm() : null;
    }
}
