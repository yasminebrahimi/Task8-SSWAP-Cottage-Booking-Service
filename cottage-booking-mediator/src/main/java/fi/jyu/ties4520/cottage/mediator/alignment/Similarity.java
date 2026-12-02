package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Our own similarity measure for ontology terms. It combines three functions:
 *
 * <ol>
 *   <li><b>Name similarity</b> - Jaro-Winkler string similarity of the
 *       (lower-cased) local names.</li>
 *   <li><b>Token similarity</b> - names are split into words (camelCase),
 *       lightly stemmed, compared word-by-word (exact, synonym, or
 *       Jaro-Winkler) and combined with a symmetric, weighted Monge-Elkan
 *       average. Generic words such as "required", "actual" or "max"
 *       get a lower weight.</li>
 *   <li><b>Datatype similarity</b> - compatibility of the value types
 *       (integer, text, date, URI, resource).</li>
 * </ol>
 *
 * total = 0.25 * name + 0.55 * token + 0.20 * datatype
 *         (x0.97 for 2-step paths, x0.85 for response terms seen only in the ontology)
 */
public final class Similarity {

    public static final double W_NAME = 0.25;
    public static final double W_TOKEN = 0.55;
    public static final double W_TYPE = 0.20;

    /** Path steps through an intermediate node are slightly penalised. */
    public static final double PATH_PENALTY = 0.97;

    /** Output terms known only from the ontology (no values in the RRG) are penalised. */
    public static final double NOT_IN_DATA_PENALTY = 0.85;

    /** Result of comparing one local term with one remote term. */
    public record Score(double total, double name, double token, double type) {
    }

    private static final Set<String> STOP_WORDS = Set.of(
            "of", "the", "a", "an", "for", "is", "has", "have", "from", "to", "in", "at", "with");

    /** Weight of a generic modifier word in the token similarity. */
    private static final double WEAK_WEIGHT = 0.25;

    /** Generic modifier words: they carry little meaning, so they get a low weight. */
    private static final Set<String> WEAK_WORDS = Set.of(
            "required", "require", "actual", "suggested", "suggestion", "max", "maximum",
            "min", "minimum", "cottage", "booking", "preferred", "desired", "wanted", "count", "name");

    /** Synonym groups; words in the same group score 0.9. */
    private static final List<Set<String>> SYNONYMS = List.of(
            Set.of("place", "people", "person", "persons", "guest", "occupant", "capacity", "pax"),
            Set.of("day", "date", "night"),
            Set.of("start", "begin", "starting", "arrival", "checkin"),
            Set.of("end", "finish", "until", "departure", "checkout"),
            Set.of("city", "town", "municipality"),
            Set.of("lake", "water", "shore", "beach"),
            Set.of("distance", "dist", "far"),
            Set.of("shift", "flex", "flexibility", "tolerance", "variation"),
            Set.of("image", "picture", "photo", "img", "imageurl"),
            Set.of("address", "location", "street"),
            Set.of("number", "id", "code", "no", "nr", "identifier"),
            Set.of("bedroom", "room", "sleepingroom"),
            Set.of("booker", "customer", "client", "user"),
            Set.of("nearest", "closest", "near"));

    private static final Map<String, Integer> SYNONYM_GROUP = new HashMap<>();

    static {
        for (int i = 0; i < SYNONYMS.size(); i++) {
            for (String word : SYNONYMS.get(i)) {
                SYNONYM_GROUP.put(word, i);
            }
        }
    }

    private Similarity() {
    }

    /** Compares a local term with a remote term. */
    public static Score compare(LocalTerm local, RemoteTerm remote) {
        String localName = local.key();
        // tokens() returns a fresh mutable list
        List<String> remoteNames = remote.localNames();
        String remoteLast = remoteNames.get(remoteNames.size() - 1);

        double name = nameSimilarity(normalise(localName), normalise(remoteLast));
        if (remoteNames.size() > 1) {
            // e.g. cottageAddress vs suggestedCottage/address: also compare the joined path
            name = Math.max(name, nameSimilarity(normalise(localName), normalise(String.join("", remoteNames))));
        }

        List<String> localTokens = tokens(localName);
        if (local.kind() == TermKind.DATE && !localTokens.contains("date")) {
            // our dates are typed as strings, so make the date meaning explicit
            localTokens.add("date");
        }
        List<String> remoteTokens = new ArrayList<>();
        for (String step : remoteNames) {
            remoteTokens.addAll(tokens(step));
        }
        double token = tokenSimilarity(localTokens, remoteTokens);
        if (remote.label() != null && !remote.label().isBlank()) {
            token = Math.max(token, tokenSimilarity(localTokens, tokens(remote.label())));
        }

        double type = TermKind.compatibility(local.kind(), remote.kind());

        double total = W_NAME * name + W_TOKEN * token + W_TYPE * type;
        if (remoteNames.size() > 1) {
            total *= PATH_PENALTY;
        }
        if (!remote.inData()) {
            total *= NOT_IN_DATA_PENALTY;
        }
        return new Score(round(total), round(name), round(token), round(type));
    }

    // ------------------------------------------------------------------
    // Token similarity (weighted, symmetric Monge-Elkan)
    // ------------------------------------------------------------------

    static double tokenSimilarity(List<String> a, List<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        return (directed(a, b) + directed(b, a)) / 2.0;
    }

    private static double directed(List<String> from, List<String> to) {
        double sum = 0;
        double weights = 0;
        for (String x : from) {
            double w = WEAK_WORDS.contains(x) ? WEAK_WEIGHT : 1.0;
            double best = 0;
            for (String y : to) {
                best = Math.max(best, wordSimilarity(x, y));
            }
            sum += w * best;
            weights += w;
        }
        return weights == 0 ? 0 : sum / weights;
    }

    static double wordSimilarity(String x, String y) {
        if (x.equals(y)) {
            return 1.0;
        }
        Integer gx = SYNONYM_GROUP.get(x);
        if (gx != null && gx.equals(SYNONYM_GROUP.get(y))) {
            return 0.9;
        }
        double jw = jaroWinkler(x, y);
        return jw >= 0.88 ? jw * 0.85 : 0.0;
    }

    /** Splits camelCase / snake_case / labels into lower-case, lightly stemmed words. */
    public static List<String> tokens(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        String spaced = text
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replaceAll("[^A-Za-z0-9]+", " ")
                .toLowerCase(Locale.ROOT)
                .trim();
        if (spaced.isEmpty()) {
            return result;
        }
        for (String word : spaced.split("\\s+")) {
            if (STOP_WORDS.contains(word)) {
                continue;
            }
            result.add(stem(word));
        }
        return result;
    }

    static String stem(String word) {
        if (WEAK_WORDS.contains(word) || SYNONYM_GROUP.containsKey(word)) {
            return word;
        }
        if (word.length() > 5 && word.endsWith("ing")) {
            return word.substring(0, word.length() - 3);
        }
        if (word.length() > 4 && word.endsWith("ies")) {
            return word.substring(0, word.length() - 3) + "y";
        }
        if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    /**
     * Jaro-Winkler, but a name fully contained in the other (e.g. "days" in
     * "requireddays") scores at least 0.5 + 0.5 * (shorter / longer).
     */
    static double nameSimilarity(String a, String b) {
        double jw = jaroWinkler(a, b);
        if (a.isEmpty() || b.isEmpty()) {
            return jw;
        }
        String shorter = a.length() <= b.length() ? a : b;
        String longer = a.length() <= b.length() ? b : a;
        if (shorter.length() >= 3 && longer.contains(shorter)) {
            jw = Math.max(jw, 0.5 + 0.5 * shorter.length() / (double) longer.length());
        }
        return jw;
    }

    private static String normalise(String name) {
        return name.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------
    // Jaro-Winkler (own implementation)
    // ------------------------------------------------------------------

    public static double jaroWinkler(String s1, String s2) {
        if (s1.equals(s2)) {
            return 1.0;
        }
        if (s1.isEmpty() || s2.isEmpty()) {
            return 0.0;
        }
        int matchDistance = Math.max(0, Math.max(s1.length(), s2.length()) / 2 - 1);
        boolean[] m1 = new boolean[s1.length()];
        boolean[] m2 = new boolean[s2.length()];
        int matches = 0;
        for (int i = 0; i < s1.length(); i++) {
            int start = Math.max(0, i - matchDistance);
            int end = Math.min(i + matchDistance + 1, s2.length());
            for (int j = start; j < end; j++) {
                if (!m2[j] && s1.charAt(i) == s2.charAt(j)) {
                    m1[i] = true;
                    m2[j] = true;
                    matches++;
                    break;
                }
            }
        }
        if (matches == 0) {
            return 0.0;
        }
        int transpositions = 0;
        int k = 0;
        for (int i = 0; i < s1.length(); i++) {
            if (!m1[i]) {
                continue;
            }
            while (!m2[k]) {
                k++;
            }
            if (s1.charAt(i) != s2.charAt(k)) {
                transpositions++;
            }
            k++;
        }
        double m = matches;
        double jaro = (m / s1.length() + m / s2.length() + (m - transpositions / 2.0) / m) / 3.0;
        int prefix = 0;
        for (int i = 0; i < Math.min(4, Math.min(s1.length(), s2.length())); i++) {
            if (s1.charAt(i) == s2.charAt(i)) {
                prefix++;
            } else {
                break;
            }
        }
        return jaro + prefix * 0.1 * (1 - jaro);
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
