package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a proposed alignment between our terms and remote terms:
 * every pair is scored with {@link Similarity}, then pairs are assigned
 * greedily (highest score first) so that each remote term is used once.
 */
public final class Matcher {

    /** Pairs scoring below this value are flagged for manual confirmation. */
    public static final double DEFAULT_THRESHOLD = 0.70;

    /** Pairs scoring below this value are not proposed at all. */
    public static final double MIN_PROPOSAL = 0.35;

    /** One candidate for a local term. */
    public record Option(RemoteTerm term, Similarity.Score score) {
    }

    /** Proposal for one local term: the chosen candidate (may be null) and all ranked options. */
    public record Row(LocalTerm local, Option proposed, List<Option> options) {
        public boolean belowThreshold(double threshold) {
            return proposed == null || proposed.score().total() < threshold;
        }
    }

    private Matcher() {
    }

    public static List<Row> match(List<LocalTerm> locals, List<RemoteTerm> remotes) {
        Map<LocalTerm, List<Option>> ranked = new LinkedHashMap<>();
        List<Object[]> allPairs = new ArrayList<>();
        for (LocalTerm local : locals) {
            List<Option> options = new ArrayList<>();
            for (RemoteTerm remote : remotes) {
                Option option = new Option(remote, Similarity.compare(local, remote));
                options.add(option);
                allPairs.add(new Object[] {local, option});
            }
            options.sort(Comparator.comparingDouble((Option o) -> o.score().total()).reversed());
            ranked.put(local, options);
        }

        // Greedy one-to-one assignment, best pairs first.
        allPairs.sort(Comparator.comparingDouble((Object[] p) -> ((Option) p[1]).score().total()).reversed());
        Map<LocalTerm, Option> chosen = new LinkedHashMap<>();
        Set<String> usedRemote = new HashSet<>();
        for (Object[] pair : allPairs) {
            LocalTerm local = (LocalTerm) pair[0];
            Option option = (Option) pair[1];
            if (option.score().total() < MIN_PROPOSAL) {
                break;
            }
            if (chosen.containsKey(local) || usedRemote.contains(option.term().key())) {
                continue;
            }
            chosen.put(local, option);
            usedRemote.add(option.term().key());
        }

        List<Row> rows = new ArrayList<>();
        for (LocalTerm local : locals) {
            rows.add(new Row(local, chosen.get(local), ranked.get(local)));
        }
        return rows;
    }

    /** Sum of the proposed scores; used to choose between alternative output structures. */
    public static double quality(List<Row> rows) {
        double sum = 0;
        for (Row row : rows) {
            if (row.proposed() != null) {
                sum += row.proposed().score().total();
            }
        }
        return sum;
    }
}
