package fi.jyu.ties4520.cottage.mediator;

import java.util.List;

import fi.jyu.ties4520.cottage.mediator.alignment.Proposal;

/**
 * Result of one Mediator call: either booking suggestions, or an alignment
 * proposal that the user has to confirm before the call can continue.
 */
public record MediatorResult(List<BookingSuggestion> suggestions, Proposal proposal, String alignmentFile) {

    public static MediatorResult ok(List<BookingSuggestion> suggestions, String alignmentFile) {
        return new MediatorResult(suggestions, null, alignmentFile);
    }

    public static MediatorResult needsAlignment(Proposal proposal) {
        return new MediatorResult(List.of(), proposal, null);
    }

    public boolean needsAlignment() {
        return proposal != null;
    }
}
