package fi.jyu.ties4520.cottage.sswap;

import java.time.LocalDate;

/** Values extracted from the b:BookingRequest subject in an incoming RIG. */
public record BookingSearchInput(
        String bookerName,
        int requiredPlaces,
        int requiredBedrooms,
        int maxDistanceFromLake,
        String requiredCity,
        int maxDistanceToCity,
        int requiredDays,
        LocalDate startingDay,
        int maxStartShift) {

    public BookingSearchInput {
        if (bookerName == null || bookerName.isBlank()) {
            throw new IllegalArgumentException("bookerName is required");
        }
        if (requiredPlaces < 1) {
            throw new IllegalArgumentException("requiredPlaces must be at least 1");
        }
        if (requiredBedrooms < 1) {
            throw new IllegalArgumentException("requiredBedrooms must be at least 1");
        }
        if (maxDistanceFromLake < 0) {
            throw new IllegalArgumentException("maxDistanceFromLake cannot be negative");
        }
        if (requiredCity == null || requiredCity.isBlank()) {
            throw new IllegalArgumentException("requiredCity is required");
        }
        if (maxDistanceToCity < 0) {
            throw new IllegalArgumentException("maxDistanceToCity cannot be negative");
        }
        if (requiredDays < 1 || requiredDays > 365) {
            throw new IllegalArgumentException("requiredDays must be between 1 and 365");
        }
        if (startingDay == null) {
            throw new IllegalArgumentException("startingDay is required");
        }
        if (maxStartShift < 0 || maxStartShift > 365) {
            throw new IllegalArgumentException("maxStartShift must be between 0 and 365");
        }
    }
}
