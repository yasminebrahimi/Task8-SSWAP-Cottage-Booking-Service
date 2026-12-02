package fi.jyu.ties4520.cottage.mediator;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.Locale;

/** Validated values submitted by the browser to the Mediator. */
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

    private static final DateTimeFormatter DATE_FORMATTER =
            new DateTimeFormatterBuilder()
                    .appendPattern("dd.MM.uuuu")
                    .toFormatter(Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT);

    public BookingSearchInput {
        bookerName = requireText(bookerName, "bookerName");
        requiredCity = requireText(requiredCity, "requiredCity");
        if (requiredPlaces < 1) {
            throw new IllegalArgumentException("requiredPlaces must be at least 1");
        }
        if (requiredBedrooms < 1) {
            throw new IllegalArgumentException("requiredBedrooms must be at least 1");
        }
        if (maxDistanceFromLake < 0) {
            throw new IllegalArgumentException("maxDistanceFromLake cannot be negative");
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

    public static LocalDate parseStartingDay(String value) {
        try {
            return LocalDate.parse(requireText(value, "startingDay"), DATE_FORMATTER);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "startingDay must be a valid date in dd.MM.yyyy format", e);
        }
    }

    public String formattedStartingDay() {
        return DATE_FORMATTER.format(startingDay);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }
}
