package fi.jyu.ties4520.cottage.mediator;

/** One booking suggestion parsed from an SSWAP Resource Response Graph. */
public record BookingSuggestion(
        String bookerName,
        String bookingNumber,
        String cottageAddress,
        String cottageImage,
        int actualCapacity,
        int actualBedrooms,
        int actualDistanceFromLake,
        String nearestCityName,
        int actualDistanceToCity,
        String bookingStart,
        String bookingEnd,
        String suggestedCottage) {
}
