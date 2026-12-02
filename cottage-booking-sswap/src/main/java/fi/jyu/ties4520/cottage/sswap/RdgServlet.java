package fi.jyu.ties4520.cottage.sswap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Step 1: The SSWAP resource description (RDG), served using HTTP GET.
 * The RDF source is maintained in Turtle and serialized as RDF/XML.
 */
@WebServlet("/CottageBookingService")
public class RdgServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private static final String BOOKING_NS = "http://localhost:8080/cottage-booking-sswap/onto/booking.owl#";
    private static final String SSWAP_NS = "http://sswapmeet.sswap.info/sswap/";

    // RDF resources
    private static final Resource BOOKING_REQUEST = ResourceFactory.createResource(BOOKING_NS + "BookingRequest");
    private static final Resource BOOKING_SUGGESTION = ResourceFactory.createResource(BOOKING_NS + "BookingSuggestion");
    private static final Resource SSWAP_SUBJECT = ResourceFactory.createResource(SSWAP_NS + "Subject");
    private static final Resource SSWAP_OBJECT = ResourceFactory.createResource(SSWAP_NS + "Object");

    // RDF properties
    // Input properties
    private static final Property BOOKER_NAME = property("bookerName");
    private static final Property REQUIRED_PLACES = property("requiredPlaces");
    private static final Property REQUIRED_BEDROOMS = property("requiredBedrooms");
    private static final Property MAX_DISTANCE_FROM_LAKE = property("maxDistanceFromLake");
    private static final Property REQUIRED_CITY = property("requiredCity");
    private static final Property MAX_DISTANCE_TO_CITY = property("maxDistanceToCity");
    private static final Property REQUIRED_DAYS = property("requiredDays");
    private static final Property STARTING_DAY = property("startingDay");
    private static final Property MAX_START_SHIFT = property("maxStartShift");

    // Output properties
    private static final Property BOOKING_NUMBER = property("bookingNumber");
    private static final Property COTTAGE_ADDRESS = property("cottageAddress");
    private static final Property COTTAGE_IMAGE = property("cottageImage");
    private static final Property ACTUAL_CAPACITY = property("actualCapacity");
    private static final Property ACTUAL_BEDROOMS = property("actualBedrooms");
    private static final Property ACTUAL_DISTANCE_FROM_LAKE = property("actualDistanceFromLake");
    private static final Property NEAREST_CITY_NAME = property("nearestCityName");
    private static final Property ACTUAL_DISTANCE_TO_CITY = property("actualDistanceToCity");
    private static final Property BOOKING_START = property("bookingStart");
    private static final Property BOOKING_END = property("bookingEnd");
    private static final Property SUGGESTED_COTTAGE = property("suggestedCottage");

    private static final Property SSWAP_MAPS_TO = ResourceFactory.createProperty(SSWAP_NS, "mapsTo");

    // Servlet variables
    private byte[] descriptionXml; // byte[] because the RDF description is loaded and serialized during
                                   // initialization. It can then be returned directly for every GET request
                                   // without repeatedly parsing and converting the Turtle file.
    private CottageSearchEngine searchEngine;

    @Override
    public void init() throws ServletException {
        try (InputStream in = getClass().getResourceAsStream("/sswap/RDG.ttl")) {
            if (in == null) {
                throw new ServletException("Missing classpath resource: /sswap/RDG.ttl");
            }

            Model rdg = ModelFactory.createDefaultModel();
            RDFDataMgr.read(rdg, in, Lang.TURTLE);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            RDFDataMgr.write(output, rdg, Lang.RDFXML);
            descriptionXml = output.toByteArray();
            rdg.close();

            // Initialize the cottage search engine
            searchEngine = new CottageSearchEngine();
        } catch (IOException | RuntimeException e) {
            throw new ServletException("Cannot initialise the SSWAP Cottage Booking service", e);
        }
    }

    /** GET: return the service Resource Description Graph (RDG). */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/rdf+xml");
        response.setCharacterEncoding("UTF-8");
        response.setContentLength(descriptionXml.length);
        try (OutputStream out = response.getOutputStream()) {
            out.write(descriptionXml);
        }
    }

    /** POST: accept a RIG, execute the search, and return a RRG. */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            Lang inputLang = inputLanguage(request.getContentType());
            try (InputStream body = request.getInputStream()) {
                Model rig = ModelFactory.createDefaultModel();
                try {
                    RDFDataMgr.read(rig, body, inputLang);

                    Resource requestSubject = findBookingRequestSubject(rig);
                    BookingSearchInput searchInput = readSearchInput(requestSubject);
                    List<BookingSuggestionData> suggestions = searchEngine.search(searchInput);

                    replaceOutputObjects(rig, requestSubject, suggestions);

                    Lang outputLang = responseLanguage(request.getHeader("Accept"));
                    response.setStatus(HttpServletResponse.SC_OK);
                    response.setCharacterEncoding("UTF-8");
                    response.setContentType(outputContentType(outputLang));
                    RDFDataMgr.write(response.getOutputStream(), rig, outputLang);
                } finally {
                    rig.close();
                }
            }
        } catch (UnsupportedRdfMediaTypeException e) {
            writeError(response, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, e.getMessage());
        } catch (RuntimeException e) {
            log("SSWAP Post failed", e);
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "The cottage Booking Service could not process the request.");
        }
    }

    @Override
    public void destroy() {
        if (searchEngine != null) {
            searchEngine.close();
        }
    }

    private static Resource findBookingRequestSubject(Model rig) {
        List<Resource> subjects = rig.listResourcesWithProperty(RDF.type, BOOKING_REQUEST).toList();
        if (subjects.size() != 1) {
            throw new IllegalArgumentException(
                    "RIG must contain exactly one resource typed booking:BookingRequest");
        }

        Resource subject = subjects.get(0);
        if (!subject.hasProperty(RDF.type, SSWAP_SUBJECT)) {
            throw new IllegalArgumentException(
                    "The booking request must also be typed sswap:Subject");
        }
        if (!subject.hasProperty(SSWAP_MAPS_TO)) {
            throw new IllegalArgumentException(
                    "The RIG BookingRequest subject must contain sswap:mapsTo");
        }
        return subject;
    }

    private static BookingSearchInput readSearchInput(Resource subject) {
        String bookerName = requiredString(subject, BOOKER_NAME);
        int requiredPlaces = requiredInt(subject, REQUIRED_PLACES);
        int requiredBedrooms = requiredInt(subject, REQUIRED_BEDROOMS);
        int maxDistanceFromLake = requiredInt(subject, MAX_DISTANCE_FROM_LAKE);
        String requiredCity = requiredString(subject, REQUIRED_CITY);
        int maxDistanceToCity = requiredInt(subject, MAX_DISTANCE_TO_CITY);
        int requiredDays = requiredInt(subject, REQUIRED_DAYS);
        LocalDate startingDay = CottageSearchEngine.parseStartingDay(
                requiredString(subject, STARTING_DAY));
        int maxStartShift = requiredInt(subject, MAX_START_SHIFT);

        return new BookingSearchInput(
                bookerName,
                requiredPlaces,
                requiredBedrooms,
                maxDistanceFromLake,
                requiredCity,
                maxDistanceToCity,
                requiredDays,
                startingDay,
                maxStartShift);
    }

    private static void replaceOutputObjects(
            Model rig,
            Resource requestSubject,
            List<BookingSuggestionData> suggestions) {

        // The RIG contains one empty placeholder object. Remove both the
        // mapping link and the placeholder triples before adding real results.
        List<RDFNode> oldOutputs = rig.listObjectsOfProperty(requestSubject, SSWAP_MAPS_TO).toList();
        rig.removeAll(requestSubject, SSWAP_MAPS_TO, null);
        for (RDFNode oldOutput : oldOutputs) {
            if (oldOutput.isResource()) {
                rig.removeAll(oldOutput.asResource(), null, null);
            }
        }

        for (BookingSuggestionData suggestion : suggestions) {
            Resource output = rig.createResource();
            output.addProperty(RDF.type, SSWAP_OBJECT);
            output.addProperty(RDF.type, BOOKING_SUGGESTION);
            output.addProperty(BOOKER_NAME, suggestion.bookerName());
            output.addProperty(BOOKING_NUMBER, suggestion.bookingNumber());
            output.addProperty(COTTAGE_ADDRESS, suggestion.cottageAddress());
            output.addProperty(COTTAGE_IMAGE,
                    rig.createTypedLiteral(suggestion.cottageImage(), XSDDatatype.XSDanyURI));
            output.addLiteral(ACTUAL_CAPACITY,
                    rig.createTypedLiteral(suggestion.actualCapacity(), XSDDatatype.XSDinteger));
            output.addLiteral(ACTUAL_BEDROOMS,
                    rig.createTypedLiteral(suggestion.actualBedrooms(), XSDDatatype.XSDinteger));
            output.addLiteral(ACTUAL_DISTANCE_FROM_LAKE,
                    rig.createTypedLiteral(suggestion.actualDistanceFromLake(), XSDDatatype.XSDinteger));
            output.addProperty(NEAREST_CITY_NAME, suggestion.nearestCityName());
            output.addLiteral(ACTUAL_DISTANCE_TO_CITY,
                    rig.createTypedLiteral(suggestion.actualDistanceToCity(), XSDDatatype.XSDinteger));
            output.addProperty(BOOKING_START,
                    CottageSearchEngine.formatDate(suggestion.bookingStart()));
            output.addProperty(BOOKING_END,
                    CottageSearchEngine.formatDate(suggestion.bookingEnd()));
            output.addProperty(SUGGESTED_COTTAGE,
                    rig.createResource(suggestion.suggestedCottageUri()));

            requestSubject.addProperty(SSWAP_MAPS_TO, output);
        }
    }

    private static String requiredString(Resource subject, Property property) {
        if (!subject.hasProperty(property)
                || !subject.getProperty(property).getObject().isLiteral()) {
            throw new IllegalArgumentException("Missing string input: " + property.getLocalName());
        }
        String value = subject.getProperty(property).getLiteral().getLexicalForm().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Input cannot be empty: " + property.getLocalName());
        }
        return value;
    }

    private static int requiredInt(Resource subject, Property property) {
        if (!subject.hasProperty(property)
                || !subject.getProperty(property).getObject().isLiteral()) {
            throw new IllegalArgumentException("Missing integer input: " + property.getLocalName());
        }
        try {
            return subject.getProperty(property).getLiteral().getInt();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "Invalid integer input: " + property.getLocalName(), e);
        }
    }

    private static Lang inputLanguage(String contentType) {
        if (contentType == null) {
            throw new UnsupportedRdfMediaTypeException(
                    "Set Content-Type to text/turtle or application/rdf+xml");
        }
        String type = contentType.toLowerCase(Locale.ROOT);
        if (type.contains("text/turtle") || type.contains("application/x-turtle")) {
            return Lang.TURTLE;
        }
        if (type.contains("application/rdf+xml") || type.contains("application/xml")) {
            return Lang.RDFXML;
        }
        throw new UnsupportedRdfMediaTypeException(
                "Unsupported Content-Type. Use text/turtle or application/rdf+xml");
    }

    private static Lang responseLanguage(String accept) {
        if (accept != null && accept.toLowerCase(Locale.ROOT).contains("text/turtle")) {
            return Lang.TURTLE;
        }
        return Lang.RDFXML;
    }

    private static String outputContentType(Lang language) {
        if (Lang.TURTLE.equals(language)) {
            return "text/turtle";
        }
        return "application/rdf+xml";
    }

    private static void writeError(
            HttpServletResponse response, int status, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.reset();
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/plain");
        response.getWriter().write(message == null ? "Invalid SSWAP request" : message);
    }

    private static Property property(String localName) {
        return ResourceFactory.createProperty(BOOKING_NS + localName);
    }

    private static class UnsupportedRdfMediaTypeException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        UnsupportedRdfMediaTypeException(String message) {
            super(message);
        }
    }
}
