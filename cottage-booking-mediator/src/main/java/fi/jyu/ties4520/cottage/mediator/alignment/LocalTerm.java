package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.List;

/**
 * A term of our own booking.owl ontology that the Mediator client understands.
 *
 * @param key   local name in booking.owl (e.g. requiredPlaces)
 * @param label human readable label shown in the alignment dialog
 * @param kind  value category
 */
public record LocalTerm(String key, String label, TermKind kind) {

    public static final String BOOKING_NS = "http://localhost:8080/cottage-booking-sswap/onto/booking.owl#";

    /** Input properties of b:BookingRequest (the sswap:Subject). */
    public static final List<LocalTerm> INPUT = List.of(
            new LocalTerm("bookerName", "Booker name", TermKind.TEXT),
            new LocalTerm("requiredPlaces", "Required places (people)", TermKind.INTEGER),
            new LocalTerm("requiredBedrooms", "Required bedrooms", TermKind.INTEGER),
            new LocalTerm("maxDistanceFromLake", "Max distance from lake (m)", TermKind.INTEGER),
            new LocalTerm("requiredCity", "Required / nearest city", TermKind.TEXT),
            new LocalTerm("maxDistanceToCity", "Max distance to city (km)", TermKind.INTEGER),
            new LocalTerm("requiredDays", "Required days", TermKind.INTEGER),
            new LocalTerm("startingDay", "Starting day", TermKind.DATE),
            new LocalTerm("maxStartShift", "Max start-day shift (± days)", TermKind.INTEGER));

    /** Output properties of b:BookingSuggestion (the sswap:Object). */
    public static final List<LocalTerm> OUTPUT = List.of(
            new LocalTerm("bookerName", "Booker name", TermKind.TEXT),
            new LocalTerm("bookingNumber", "Booking number", TermKind.TEXT),
            new LocalTerm("cottageAddress", "Cottage address", TermKind.TEXT),
            new LocalTerm("cottageImage", "Cottage image URL", TermKind.URI),
            new LocalTerm("actualCapacity", "Capacity (places)", TermKind.INTEGER),
            new LocalTerm("actualBedrooms", "Bedrooms", TermKind.INTEGER),
            new LocalTerm("actualDistanceFromLake", "Distance from lake (m)", TermKind.INTEGER),
            new LocalTerm("nearestCityName", "Nearest city", TermKind.TEXT),
            new LocalTerm("actualDistanceToCity", "Distance to city (km)", TermKind.INTEGER),
            new LocalTerm("bookingStart", "Booking start day", TermKind.DATE),
            new LocalTerm("bookingEnd", "Booking end day", TermKind.DATE),
            new LocalTerm("suggestedCottage", "Suggested cottage", TermKind.RESOURCE));

    /** Our classes, used for the (informative) class alignment. */
    public static final List<LocalTerm> CLASSES = List.of(
            new LocalTerm("BookingRequest", "Booking request (input)", TermKind.RESOURCE),
            new LocalTerm("BookingSuggestion", "Booking suggestion (output)", TermKind.RESOURCE));

    public String uri() {
        return BOOKING_NS + key;
    }
}
