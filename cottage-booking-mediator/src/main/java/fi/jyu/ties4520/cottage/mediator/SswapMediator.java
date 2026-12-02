package fi.jyu.ties4520.cottage.mediator;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RiotException;

import fi.jyu.ties4520.cottage.mediator.alignment.AlignmentEngine;
import fi.jyu.ties4520.cottage.mediator.alignment.AlignmentStore;
import fi.jyu.ties4520.cottage.mediator.alignment.OntologyLoader;
import fi.jyu.ties4520.cottage.mediator.alignment.ServiceAlignment;

/**
 * Performs the SSWAP Mediator exchange:
 * GET RDG -> (align) -> fill input values and create RIG -> POST RIG -> (align) -> parse RRG.
 */
public class SswapMediator {

    private static final int MAX_RDF_BYTES = 5 * 1024 * 1024;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient httpClient;
    private final AlignmentStore store;
    private final OntologyLoader ontologyLoader = new OntologyLoader();

    public SswapMediator() {
        this(new AlignmentStore());
    }

    public SswapMediator(AlignmentStore store) {
        this.store = store;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * Invokes the remote service. Task 8: before the RIG is created (and before the
     * RRG is read) the Mediator needs a confirmed alignment between our booking.owl
     * and the remote service's ontology. If it does not exist yet, an automatically
     * created proposal is returned instead of suggestions, and the UI asks the user
     * to confirm or correct it.
     */
    public MediatorResult invoke(String serviceUrl, BookingSearchInput input, List<String> ontologyUrls)
            throws MediatorException {
        URI endpoint = validateServiceUri(serviceUrl);
        String serviceKey = endpoint.toString();

        Model rdg = getRemoteRdg(endpoint);
        Model rrg = null;
        try {
            ServiceAlignment alignment = store.load(serviceKey);

            // Step 1: alignment of the request (built from the RDG + remote ontology)
            if (alignment == null || !alignment.input.confirmed) {
                OntologyLoader.Loaded ontology = ontologyLoader.load(rdg, ontologyUrls);
                try {
                    return MediatorResult.needsAlignment(
                            AlignmentEngine.proposeInput(serviceKey, rdg, ontology));
                } catch (RuntimeException e) {
                    throw new MediatorException(502,
                            "Could not analyse the remote RDG for alignment: " + e.getMessage(), e);
                }
            }

            // Step 2: RDG -> RIG using the remote property names and datatypes
            try {
                AlignmentEngine.fillRig(rdg, localValues(input), alignment);
            } catch (RuntimeException e) {
                throw new MediatorException(502,
                        "Could not create the RIG from the remote RDG: " + e.getMessage(), e);
            }
            rrg = postRig(endpoint, serializeRdfXml(rdg));

            // Step 3: alignment of the response (built from the RRG + remote ontology)
            if (!alignment.output.confirmed) {
                List<String> sources = new ArrayList<>(ontologyUrls == null ? List.of() : ontologyUrls);
                sources.addAll(alignment.ontologySources);
                OntologyLoader.Loaded ontology = ontologyLoader.load(rrg, sources);
                try {
                    return MediatorResult.needsAlignment(
                            AlignmentEngine.proposeOutput(serviceKey, rrg, ontology));
                } catch (RuntimeException e) {
                    throw new MediatorException(502,
                            "Could not analyse the remote RRG for alignment: " + e.getMessage(), e);
                }
            }

            // Step 4: RRG -> our suggestions using the aligned property paths
            return MediatorResult.ok(readSuggestions(rrg, alignment),
                    store.jsonFile(serviceKey).getFileName().toString());
        } finally {
            rdg.close();
            if (rrg != null) {
                rrg.close();
            }
        }
    }

    /** Our request values keyed by booking.owl local names (dates as dd.MM.yyyy). */
    private static Map<String, String> localValues(BookingSearchInput input) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("bookerName", input.bookerName());
        values.put("requiredPlaces", Integer.toString(input.requiredPlaces()));
        values.put("requiredBedrooms", Integer.toString(input.requiredBedrooms()));
        values.put("maxDistanceFromLake", Integer.toString(input.maxDistanceFromLake()));
        values.put("requiredCity", input.requiredCity());
        values.put("maxDistanceToCity", Integer.toString(input.maxDistanceToCity()));
        values.put("requiredDays", Integer.toString(input.requiredDays()));
        values.put("startingDay", input.formattedStartingDay());
        values.put("maxStartShift", Integer.toString(input.maxStartShift()));
        return values;
    }

    private Model getRemoteRdg(URI endpoint) throws MediatorException {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/rdf+xml")
                .GET()
                .build();

        HttpResponse<InputStream> response = send(request, "GET RDG");
        byte[] body = readLimitedBody(response, "RDG");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw upstreamStatusError("GET RDG", response.statusCode(), body);
        }
        return parseRemoteGraph(body, response.headers().firstValue("Content-Type").orElse(""),
                endpoint, "RDG");
    }

    private Model postRig(URI endpoint, byte[] rigBytes) throws MediatorException {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/rdf+xml; charset=UTF-8")
                .header("Accept", "application/rdf+xml")
                .POST(HttpRequest.BodyPublishers.ofByteArray(rigBytes))
                .build();

        HttpResponse<InputStream> response = send(request, "POST RIG");
        byte[] body = readLimitedBody(response, "RRG");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw upstreamStatusError("POST RIG", response.statusCode(), body);
        }
        return parseRemoteGraph(body, response.headers().firstValue("Content-Type").orElse(""),
                endpoint, "RRG");
    }

    private HttpResponse<InputStream> send(HttpRequest request, String operation)
            throws MediatorException {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new MediatorException(504,
                    "The remote SSWAP service timed out during " + operation + ".", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MediatorException(504,
                    "The remote SSWAP service request was interrupted during " + operation + ".", e);
        } catch (IOException e) {
            throw new MediatorException(502,
                    "Could not reach the remote SSWAP service during " + operation + ". Check the service URL and server status.",
                    e);
        }
    }

    private static byte[] readLimitedBody(HttpResponse<InputStream> response, String label)
            throws MediatorException {
        try (InputStream body = response.body()) {
            byte[] bytes = body.readNBytes(MAX_RDF_BYTES + 1);
            if (bytes.length > MAX_RDF_BYTES) {
                throw new MediatorException(502,
                        "The remote service returned an " + label + " larger than 5 MB.");
            }
            return bytes;
        } catch (IOException e) {
            throw new MediatorException(502,
                    "Could not read the remote service's " + label + " response.", e);
        }
    }

    private static MediatorException upstreamStatusError(String operation, int status, byte[] body) {
        String detail = new String(body, java.nio.charset.StandardCharsets.UTF_8).trim();
        if (detail.length() > 350) {
            detail = detail.substring(0, 350) + "…";
        }
        String message = "Remote service returned HTTP " + status + " during " + operation + ".";
        if (!detail.isEmpty()) {
            message += " Response: " + detail;
        }
        return new MediatorException(502, message);
    }

    private static Model parseRemoteGraph(byte[] body, String contentType, URI base, String label)
            throws MediatorException {
        Model model = ModelFactory.createDefaultModel();
        try {
            RDFDataMgr.read(model, new ByteArrayInputStream(body), base.toString(),
                    languageFor(contentType));
            return model;
        } catch (RuntimeException e) {
            model.close();
            if (e instanceof RiotException || e instanceof IllegalArgumentException) {
                throw new MediatorException(502,
                        "The remote service returned an invalid or unsupported RDF " + label + ".", e);
            }
            throw e;
        }
    }

    private static Lang languageFor(String contentType) {
        String mediaType = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (mediaType.contains("text/turtle") || mediaType.contains("application/x-turtle")) {
            return Lang.TURTLE;
        }
        if (mediaType.contains("n-triples") || mediaType.contains("ntriples")) {
            return Lang.NTRIPLES;
        }
        // The Cottage Booking service's default response is RDF/XML. Treat
        // application/xml and unspecified media types as RDF/XML as well.
        return Lang.RDFXML;
    }

    private static byte[] serializeRdfXml(Model model) throws MediatorException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            RDFDataMgr.write(output, model, Lang.RDFXML);
            return output.toByteArray();
        } catch (RuntimeException e) {
            throw new MediatorException(502, "Could not create the SSWAP RIG RDF/XML graph.", e);
        }
    }

    private static List<BookingSuggestion> readSuggestions(Model rrg, ServiceAlignment alignment)
            throws MediatorException {
        try {
            List<BookingSuggestion> suggestions = new ArrayList<>();
            for (Map<String, String> row : AlignmentEngine.readSuggestions(rrg, alignment)) {
                suggestions.add(new BookingSuggestion(
                        row.get("bookerName"),
                        row.get("bookingNumber"),
                        row.get("cottageAddress"),
                        row.get("cottageImage"),
                        toInt(row.get("actualCapacity")),
                        toInt(row.get("actualBedrooms")),
                        toInt(row.get("actualDistanceFromLake")),
                        row.get("nearestCityName"),
                        toInt(row.get("actualDistanceToCity")),
                        row.get("bookingStart"),
                        row.get("bookingEnd"),
                        row.get("suggestedCottage")));
            }
            suggestions.sort(Comparator
                    .comparing((BookingSuggestion suggestion) -> sortableDate(suggestion.bookingStart()))
                    .thenComparing(suggestion -> suggestion.cottageAddress() == null ? "" : suggestion.cottageAddress()));
            return List.copyOf(suggestions);
        } catch (RuntimeException e) {
            throw new MediatorException(502,
                    "The remote RRG could not be read with the saved alignment: " + e.getMessage(), e);
        }
    }

    private static int toInt(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            try {
                return (int) Math.round(Double.parseDouble(value.trim()));
            } catch (NumberFormatException e2) {
                return 0;
            }
        }
    }

    private static LocalDate sortableDate(String value) {
        try {
            return BookingSearchInput.parseStartingDay(value);
        } catch (RuntimeException e) {
            return LocalDate.MAX;
        }
    }

    private static URI validateServiceUri(String serviceUrl) throws MediatorException {
        if (serviceUrl == null || serviceUrl.isBlank()) {
            throw new MediatorException(400, "serviceUrl is required.");
        }
        try {
            URI uri = URI.create(serviceUrl.trim());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getFragment() != null) {
                throw new IllegalArgumentException("Only absolute HTTP or HTTPS service URLs are supported.");
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new MediatorException(400,
                    "Invalid serviceUrl. Enter the full HTTP/HTTPS URL of the SSWAP endpoint.", e);
        }
    }
}
