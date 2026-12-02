package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.List;

/**
 * A term (property, or a path of properties) of a remote service's ontology.
 *
 * @param path     property URIs; one element for a direct property, two for a path
 *                 such as suggestedCottage / address
 * @param label    rdfs:label if known, otherwise null
 * @param kind     value category
 * @param datatype XSD datatype URI of the values if known (used to create typed literals), otherwise null
 * @param inData   true if the term was observed in the service's graph (RDG/RRG), false if it is
 *                 only known from the ontology (and may therefore have no values)
 */
public record RemoteTerm(List<String> path, String label, TermKind kind, String datatype, boolean inData) {

    public RemoteTerm {
        path = List.copyOf(path);
    }

    public RemoteTerm(List<String> path, String label, TermKind kind, String datatype) {
        this(path, label, kind, datatype, true);
    }

    public RemoteTerm(List<String> path, String label, TermKind kind) {
        this(path, label, kind, null, true);
    }

    /** Stable identifier, used in JSON and in the dialog. */
    public String key() {
        return String.join(" / ", path);
    }

    /** Short readable form, e.g. "suggestedCottage / address". */
    public String display() {
        return String.join(" / ", localNames());
    }

    /** Local names of all path steps, used for tokenisation. */
    public List<String> localNames() {
        List<String> names = new ArrayList<>();
        for (String uri : path) {
            names.add(localName(uri));
        }
        return names;
    }

    public static String localName(String uri) {
        if (uri == null) {
            return "";
        }
        int cut = Math.max(uri.lastIndexOf('#'), uri.lastIndexOf('/'));
        return cut >= 0 && cut < uri.length() - 1 ? uri.substring(cut + 1) : uri;
    }
}
