package fi.jyu.ties4520.cottage.sswap;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.ResIterator;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.rdf.model.StmtIterator;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;

/**
 * Performs the same cottage filtering and inclusive date-overlap checks as
 * the Task 6 search, using the supplied cottages.ttl dataset.
 */
public class CottageSearchEngine implements AutoCloseable {

    private static final String COTTAGE_NS =
            "http://localhost:8080/cottage-booking/onto/cottage.owl#";

    private static final Property HAS_ADDRESS = property("hasAddress");
    private static final Property HAS_IMAGE = property("hasImage");
    private static final Property HAS_CAPACITY = property("hasCapacity");
    private static final Property HAS_BEDROOMS = property("hasBedrooms");
    private static final Property DISTANCE_FROM_LAKE = property("distanceFromLake");
    private static final Property NEAREST_CITY = property("nearestCity");
    private static final Property CITY_NAME = property("cityName");
    private static final Property DISTANCE_TO_CITY = property("distanceToCity");
    private static final Property HAS_BOOKED_PERIOD = property("hasBookedPeriod");
    private static final Property PERIOD_START = property("periodStart");
    private static final Property PERIOD_END = property("periodEnd");
    private static final Resource COTTAGE_CLASS = resource("Cottage");

    private static final DateTimeFormatter INPUT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter OUTPUT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT);

    // Matches the BK-1001, BK-1002 style used in the supplied RRG example.
    // This counter is process-local; persistent IDs would require a database.
    private static final AtomicLong BOOKING_COUNTER = new AtomicLong(1000);

    private final Model cottageModel;

    public CottageSearchEngine() throws IOException {
        cottageModel = ModelFactory.createDefaultModel();
        try (InputStream in = getClass().getResourceAsStream("/data/cottages.ttl")) {
            if (in == null) {
                throw new IOException("Missing classpath resource /data/cottages.ttl");
            }
            RDFDataMgr.read(cottageModel, in, Lang.TURTLE);
        } catch (RuntimeException e) {
            cottageModel.close();
            throw new IOException("Could not parse /data/cottages.ttl", e);
        }
    }

    /**
     * Search is synchronized because the Jena Model is shared and treated as
     * read-only by servlet requests.
     */
    public synchronized List<BookingSuggestionData> search(BookingSearchInput input) {
        List<BookingSuggestionData> suggestions = new ArrayList<>();
        ResIterator cottages = cottageModel.listResourcesWithProperty(RDF.type, COTTAGE_CLASS);

        try {
            while (cottages.hasNext()) {
                Resource cottage = cottages.nextResource();

                int capacity = intValue(cottage, HAS_CAPACITY);
                int bedrooms = intValue(cottage, HAS_BEDROOMS);
                int lakeDistance = intValue(cottage, DISTANCE_FROM_LAKE);
                int cityDistance = intValue(cottage, DISTANCE_TO_CITY);
                Resource city = resourceValue(cottage, NEAREST_CITY);
                String cityName = stringValue(city, CITY_NAME);

                if (capacity < input.requiredPlaces()
                        || bedrooms < input.requiredBedrooms()
                        || lakeDistance > input.maxDistanceFromLake()
                        || cityDistance > input.maxDistanceToCity()
                        || !cityName.equalsIgnoreCase(input.requiredCity().trim())) {
                    continue;
                }

                String address = stringValue(cottage, HAS_ADDRESS);
                String image = stringValue(cottage, HAS_IMAGE);

                for (int shift = -input.maxStartShift();
                        shift <= input.maxStartShift(); shift++) {
                    LocalDate start = input.startingDay().plusDays(shift);
                    // The source data defines booked start/end dates as inclusive.
                    LocalDate end = start.plusDays(input.requiredDays() - 1L);

                    if (isAvailable(cottage, start, end)) {
                        String bookingNumber = "BK-" + BOOKING_COUNTER.incrementAndGet();
                        suggestions.add(new BookingSuggestionData(
                                input.bookerName().trim(),
                                bookingNumber,
                                address,
                                image,
                                capacity,
                                bedrooms,
                                lakeDistance,
                                cityName,
                                cityDistance,
                                start,
                                end,
                                cottage.getURI()));
                    }
                }
            }
        } finally {
            cottages.close();
        }

        suggestions.sort(Comparator
                .comparing(BookingSuggestionData::bookingStart)
                .thenComparing(BookingSuggestionData::cottageAddress));
        return suggestions;
    }

    private boolean isAvailable(Resource cottage, LocalDate candidateStart, LocalDate candidateEnd) {
        StmtIterator bookedPeriods = cottage.listProperties(HAS_BOOKED_PERIOD);
        try {
            while (bookedPeriods.hasNext()) {
                RDFNode periodNode = bookedPeriods.nextStatement().getObject();
                if (!periodNode.isResource()) {
                    throw new IllegalStateException("hasBookedPeriod must point to a resource");
                }
                Resource period = periodNode.asResource();
                LocalDate bookedStart = LocalDate.parse(stringValue(period, PERIOD_START));
                LocalDate bookedEnd = LocalDate.parse(stringValue(period, PERIOD_END));

                if (bookedEnd.isBefore(bookedStart)) {
                    throw new IllegalStateException("Booked period end precedes start: " + period);
                }

                // Inclusive overlap: [candidateStart, candidateEnd] vs [bookedStart, bookedEnd].
                boolean overlaps = !candidateEnd.isBefore(bookedStart)
                        && !candidateStart.isAfter(bookedEnd);
                if (overlaps) {
                    return false;
                }
            }
            return true;
        } finally {
            bookedPeriods.close();
        }
    }

    private static int intValue(Resource subject, Property property) {
        Statement statement = subject.getProperty(property);
        if (statement == null || !statement.getObject().isLiteral()) {
            throw new IllegalStateException("Missing integer property " + property + " on " + subject);
        }
        Literal literal = statement.getLiteral();
        try {
            return literal.getInt();
        } catch (RuntimeException e) {
            throw new IllegalStateException("Invalid integer property " + property + " on " + subject, e);
        }
    }

    private static String stringValue(Resource subject, Property property) {
        Statement statement = subject.getProperty(property);
        if (statement == null || !statement.getObject().isLiteral()) {
            throw new IllegalStateException("Missing literal property " + property + " on " + subject);
        }
        return statement.getLiteral().getLexicalForm().trim();
    }

    private static Resource resourceValue(Resource subject, Property property) {
        Statement statement = subject.getProperty(property);
        if (statement == null || !statement.getObject().isResource()) {
            throw new IllegalStateException("Missing resource property " + property + " on " + subject);
        }
        return statement.getResource();
    }

    private static Property property(String localName) {
        return ResourceFactory.createProperty(COTTAGE_NS + localName);
    }

    private static Resource resource(String localName) {
        return ResourceFactory.createResource(COTTAGE_NS + localName);
    }

    public static LocalDate parseStartingDay(String value) {
        try {
            return LocalDate.parse(value.trim(), INPUT_DATE_FORMAT);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("startingDay must use dd.MM.yyyy", e);
        }
    }

    public static String formatDate(LocalDate value) {
        return OUTPUT_DATE_FORMAT.format(value);
    }

    @Override
    public void close() {
        cottageModel.close();
    }
}
