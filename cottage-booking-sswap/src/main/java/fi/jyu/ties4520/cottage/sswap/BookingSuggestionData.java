package fi.jyu.ties4520.cottage.sswap;

import java.time.LocalDate;

/** One available cottage/date combination to be written as an SSWAP Object. */
public record BookingSuggestionData(
        String bookerName,
        String bookingNumber,
        String cottageAddress,
        String cottageImage,
        int actualCapacity,
        int actualBedrooms,
        int actualDistanceFromLake,
        String nearestCityName,
        int actualDistanceToCity,
        LocalDate bookingStart,
        LocalDate bookingEnd,
        String suggestedCottageUri) {
}
