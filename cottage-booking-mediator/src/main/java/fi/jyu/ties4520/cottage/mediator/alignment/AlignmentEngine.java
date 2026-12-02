package fi.jyu.ties4520.cottage.mediator.alignment;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.jena.datatypes.RDFDatatype;
import org.apache.jena.datatypes.TypeMapper;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;

/**
 * Creates alignment proposals and applies confirmed alignments:
 * <ul>
 *   <li>input: writes our request values into the remote RDG using the remote
 *       property names and datatypes (this produces the RIG);</li>
 *   <li>output: reads the remote RRG through the aligned property paths and
 *       converts the values to our format (e.g. 2027-06-18 to 18.06.2027).</li>
 * </ul>
 */
public final class AlignmentEngine {

    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";
    private static final Pattern ISO_DATE = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2}).*");
    private static final DateTimeFormatter OUR_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private AlignmentEngine() {
    }

    // ------------------------------------------------------------------
    // Proposals
    // ------------------------------------------------------------------

    public static Proposal proposeInput(String serviceUrl, Model rdg, OntologyLoader.Loaded ontology) {
        List<RemoteTerm> candidates = VocabularyCollector.inputTerms(rdg, ontology.model());
        List<Matcher.Row> rows = Matcher.match(LocalTerm.INPUT, candidates);
        Resource subject = VocabularyCollector.subject(rdg);
        List<ServiceAlignment.ClassMapping> classes = List.of(
                bestClass(LocalTerm.CLASSES.get(0), VocabularyCollector.domainTypes(subject)));
        return new Proposal("input", serviceUrl, Matcher.DEFAULT_THRESHOLD, "", List.of(),
                classes, rows, candidates, ontology.sources());
    }

    public static Proposal proposeOutput(String serviceUrl, Model rrg, OntologyLoader.Loaded ontology) {
        String bestAnchor = "";
        List<Matcher.Row> bestRows = null;
        List<RemoteTerm> bestCandidates = List.of();
        double bestQuality = -1;
        List<String> anchors = VocabularyCollector.anchorCandidates(rrg);
        for (String anchor : anchors) {
            VocabularyCollector.OutputVocabulary vocabulary =
                    VocabularyCollector.outputTerms(rrg, ontology.model(), anchor);
            if (vocabulary.terms().isEmpty()) {
                continue;
            }
            List<Matcher.Row> rows = Matcher.match(LocalTerm.OUTPUT, vocabulary.terms());
            double quality = Matcher.quality(rows);
            if (quality > bestQuality) {
                bestQuality = quality;
                bestAnchor = anchor;
                bestRows = rows;
                bestCandidates = vocabulary.terms();
            }
        }
        if (bestRows == null) {
            bestRows = Matcher.match(LocalTerm.OUTPUT, List.of());
        }

        List<String> nodeTypes = new ArrayList<>();
        for (Resource node : VocabularyCollector.suggestionNodes(rrg, bestAnchor)) {
            for (String type : VocabularyCollector.domainTypes(node)) {
                if (!nodeTypes.contains(type)) {
                    nodeTypes.add(type);
                }
            }
        }
        List<ServiceAlignment.ClassMapping> classes = List.of(bestClass(LocalTerm.CLASSES.get(1), nodeTypes));
        return new Proposal("output", serviceUrl, Matcher.DEFAULT_THRESHOLD, bestAnchor, anchors,
                classes, bestRows, bestCandidates, ontology.sources());
    }

    private static ServiceAlignment.ClassMapping bestClass(LocalTerm local, List<String> remoteClasses) {
        ServiceAlignment.ClassMapping best = new ServiceAlignment.ClassMapping();
        best.local = local.key();
        best.score = 0;
        for (String remote : remoteClasses) {
            double score = Similarity.compare(local, new RemoteTerm(List.of(remote), null, TermKind.RESOURCE)).total();
            if (best.remote == null || score > best.score) {
                best.remote = remote;
                best.score = score;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------
    // Input transformation: RDG -> RIG
    // ------------------------------------------------------------------

    /**
     * Writes the request values (keyed by our local names, lexical form; dates as dd.MM.yyyy)
     * into the RDG subject using the aligned remote properties.
     */
    public static void fillRig(Model rdg, Map<String, String> values, ServiceAlignment alignment) {
        Resource subject = VocabularyCollector.subject(rdg);
        for (LocalTerm local : LocalTerm.INPUT) {
            ServiceAlignment.Mapping mapping = alignment.input.find(local.key());
            String value = values.get(local.key());
            if (mapping == null || !mapping.isMapped() || value == null) {
                continue;
            }
            Property property = rdg.createProperty(mapping.remotePath.get(0));

            String datatype = existingDatatype(subject, property);
            if (datatype == null) {
                datatype = mapping.remoteDatatype;
            }
            rdg.removeAll(subject, property, null);
            subject.addProperty(property, literalFor(rdg, local.kind(), value, datatype));
        }
    }

    private static String existingDatatype(Resource subject, Property property) {
        Statement st = subject.getProperty(property);
        if (st != null && st.getObject().isLiteral()) {
            String dt = st.getObject().asLiteral().getDatatypeURI();
            if (dt != null && !dt.endsWith("#string") && !dt.endsWith("#langString")) {
                return dt;
            }
        }
        return null;
    }

    private static Literal literalFor(Model model, TermKind ourKind, String value, String remoteDatatype) {
        TermKind remoteKind = TermKind.fromDatatype(remoteDatatype);
        if (ourKind == TermKind.DATE) {
            if (remoteKind == TermKind.DATE) {
                String iso = toIsoDate(value);
                if (remoteDatatype.endsWith("#dateTime")) {
                    return model.createTypedLiteral(iso + "T00:00:00", XSDDatatype.XSDdateTime);
                }
                return model.createTypedLiteral(iso, XSDDatatype.XSDdate);
            }
            return model.createLiteral(value);
        }
        if (ourKind == TermKind.INTEGER) {
            RDFDatatype type = remoteKind == TermKind.INTEGER
                    ? TypeMapper.getInstance().getSafeTypeByName(remoteDatatype)
                    : XSDDatatype.XSDinteger;
            return model.createTypedLiteral(value, type);
        }
        return model.createLiteral(value);
    }

    // ------------------------------------------------------------------
    // Output transformation: RRG -> our suggestion fields
    // ------------------------------------------------------------------

    /** Reads every suggestion as a map: our local name -> value in our format. */
    public static List<Map<String, String>> readSuggestions(Model rrg, ServiceAlignment alignment) {
        List<Map<String, String>> result = new ArrayList<>();
        ServiceAlignment.Mapping numberMapping = alignment.output.find("bookingNumber");
        for (Resource node : VocabularyCollector.suggestionNodes(rrg, alignment.output.anchor)) {
            Map<String, String> row = new LinkedHashMap<>();
            boolean hasData = false;
            for (LocalTerm local : LocalTerm.OUTPUT) {
                ServiceAlignment.Mapping mapping = alignment.output.find(local.key());
                String value = "";
                if (mapping != null && mapping.isMapped()) {
                    RDFNode node2 = follow(node, mapping.remotePath);
                    if (node2 != null) {
                        value = convert(node2, local.kind());
                        if (!value.isEmpty()) {
                            hasData = true;
                        }
                    }
                }
                row.put(local.key(), value);
            }
            // skip empty output templates (like the sswap:Object in an RDG)
            boolean templateLike = numberMapping != null && numberMapping.isMapped()
                    && row.get("bookingNumber").isEmpty();
            if (hasData && !templateLike) {
                result.add(row);
            }
        }
        return result;
    }

    private static RDFNode follow(Resource start, List<String> path) {
        Resource current = start;
        for (int i = 0; i < path.size(); i++) {
            Statement st = current.getProperty(current.getModel().createProperty(path.get(i)));
            if (st == null) {
                return null;
            }
            RDFNode object = st.getObject();
            if (i == path.size() - 1) {
                return object;
            }
            if (!object.isResource()) {
                return null;
            }
            current = object.asResource();
        }
        return null;
    }

    private static String convert(RDFNode node, TermKind ourKind) {
        if (node.isURIResource()) {
            return node.asResource().getURI();
        }
        if (!node.isLiteral()) {
            return "";
        }
        String lexical = node.asLiteral().getLexicalForm().trim();
        if (ourKind == TermKind.DATE) {
            var m = ISO_DATE.matcher(lexical);
            if (m.matches()) {
                return m.group(3) + "." + m.group(2) + "." + m.group(1);
            }
        }
        if (ourKind == TermKind.INTEGER && lexical.contains(".")) {
            try {
                return Long.toString(Math.round(Double.parseDouble(lexical)));
            } catch (NumberFormatException ignored) {
                return lexical;
            }
        }
        return lexical;
    }

    static String toIsoDate(String ourDate) {
        try {
            return LocalDate.parse(ourDate, OUR_DATE).toString();
        } catch (RuntimeException e) {
            return ourDate;
        }
    }

    /** True if a datatype URI is an XSD datatype. */
    static boolean isXsd(String uri) {
        return uri != null && uri.startsWith(XSD);
    }
}
