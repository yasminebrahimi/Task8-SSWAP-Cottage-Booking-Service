package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Confirmed alignment between our booking.owl and the ontology of one remote
 * service. Stored as JSON (one file per remote service).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ServiceAlignment {

    public String serviceUrl;
    public String created;
    public String updated;
    public double threshold = Matcher.DEFAULT_THRESHOLD;
    public String method = "0.25*JaroWinkler(name) + 0.55*token/synonym similarity + 0.20*datatype compatibility";
    public List<String> ontologySources = new ArrayList<>();

    /** Mapping of the request (sswap:Subject) properties; built from the RDG + ontologies. */
    public Stage input = new Stage();

    /** Mapping of the response (sswap:Object) properties; built from the RRG + ontologies. */
    public Stage output = new Stage();

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Stage {
        public boolean confirmed;

        /**
         * Output only: property that leads from the sswap:Object to each suggestion node
         * (empty when the sswap:Object itself is the suggestion, as in our own service).
         */
        public String anchor = "";

        public List<ClassMapping> classes = new ArrayList<>();
        public List<Mapping> mappings = new ArrayList<>();

        @JsonIgnore
        public Mapping find(String localKey) {
            for (Mapping mapping : mappings) {
                if (localKey.equals(mapping.local)) {
                    return mapping;
                }
            }
            return null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Mapping {
        /** Local name in booking.owl. */
        public String local;
        /** Remote property path (empty = no correspondence). */
        public List<String> remotePath = new ArrayList<>();
        public String remoteDatatype;
        public String remoteKind;
        public String display;
        public double score;
        /** true = accepted automatic proposal, false = chosen or changed manually. */
        public boolean automatic;

        @JsonIgnore
        public boolean isMapped() {
            return remotePath != null && !remotePath.isEmpty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ClassMapping {
        public String local;
        public String remote;
        public double score;
    }
}
