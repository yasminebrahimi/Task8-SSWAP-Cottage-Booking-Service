package fi.jyu.ties4520.cottage.mediator.alignment;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.OWL;
import org.apache.jena.vocabulary.RDF;

/**
 * Collects the remote ontology needed for alignment. Sources, in order:
 * <ol>
 *   <li>the RDG / RRG graph itself,</li>
 *   <li>owl:imports found in any loaded graph,</li>
 *   <li>the namespaces of the classes used in the RDG (dereferenced),</li>
 *   <li>ontology URLs given by the user in the Mediator form.</li>
 * </ol>
 * Unreachable sources are skipped silently.
 */
public final class OntologyLoader {

    private static final String SSWAP_NS = "http://sswapmeet.sswap.info/sswap/";
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_DOCUMENTS = 10;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Result: merged model plus the URLs that were loaded successfully. */
    public record Loaded(Model model, List<String> sources) {
    }

    public Loaded load(Model serviceGraph, List<String> userOntologyUrls) {
        Model merged = ModelFactory.createDefaultModel();
        merged.add(serviceGraph);
        merged.setNsPrefixes(serviceGraph.getNsPrefixMap());

        Set<String> queue = new LinkedHashSet<>();
        if (userOntologyUrls != null) {
            for (String url : userOntologyUrls) {
                if (url != null && !url.isBlank()) {
                    queue.add(url.trim());
                }
            }
        }
        queue.addAll(importsOf(serviceGraph));
        queue.addAll(classNamespaces(serviceGraph));

        Set<String> tried = new LinkedHashSet<>();
        List<String> loaded = new ArrayList<>();
        while (!queue.isEmpty() && tried.size() < MAX_DOCUMENTS) {
            String url = queue.iterator().next();
            queue.remove(url);
            if (!tried.add(url)) {
                continue;
            }
            Model doc = fetch(url);
            if (doc == null) {
                continue;
            }
            loaded.add(url);
            merged.add(doc);
            for (String imported : importsOf(doc)) {
                if (!tried.contains(imported)) {
                    queue.add(imported);
                }
            }
        }
        return new Loaded(merged, loaded);
    }

    private static Set<String> importsOf(Model model) {
        Set<String> result = new LinkedHashSet<>();
        for (Statement st : model.listStatements(null, OWL.imports, (RDFNode) null).toList()) {
            if (st.getObject().isURIResource()) {
                result.add(st.getObject().asResource().getURI());
            }
        }
        return result;
    }

    /** Document URLs of the namespaces of classes used in the graph (e.g. http://x/onto.owl#Request -> http://x/onto.owl). */
    private static Set<String> classNamespaces(Model model) {
        Set<String> result = new LinkedHashSet<>();
        for (Statement st : model.listStatements(null, RDF.type, (RDFNode) null).toList()) {
            RDFNode type = st.getObject();
            if (!type.isURIResource()) {
                continue;
            }
            String uri = type.asResource().getURI();
            if (uri.startsWith(SSWAP_NS) || uri.startsWith("http://www.w3.org/")) {
                continue;
            }
            int hash = uri.indexOf('#');
            if (hash > 0) {
                result.add(uri.substring(0, hash));
            }
        }
        return result;
    }

    private Model fetch(String url) {
        try {
            URI uri = URI.create(url);
            if (uri.getScheme() == null || !(uri.getScheme().equalsIgnoreCase("http")
                    || uri.getScheme().equalsIgnoreCase("https"))) {
                return null;
            }
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("Accept", "application/rdf+xml, text/turtle;q=0.9, */*;q=0.5")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            byte[] body;
            try (InputStream in = response.body()) {
                body = in.readNBytes(MAX_BYTES);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return null;
            }
            String contentType = response.headers().firstValue("Content-Type").orElse("");
            return parseAny(body, contentType, url);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Parses with the declared language first, then falls back to RDF/XML and Turtle. */
    public static Model parseAny(byte[] body, String contentType, String base) {
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        List<Lang> order = new ArrayList<>();
        if (ct.contains("turtle") || ct.contains("n3")) {
            order.add(Lang.TURTLE);
        } else if (ct.contains("rdf+xml") || ct.contains("xml")) {
            order.add(Lang.RDFXML);
        }
        if (!order.contains(Lang.RDFXML)) {
            order.add(Lang.RDFXML);
        }
        if (!order.contains(Lang.TURTLE)) {
            order.add(Lang.TURTLE);
        }
        for (Lang lang : order) {
            Model model = ModelFactory.createDefaultModel();
            try {
                RDFDataMgr.read(model, new ByteArrayInputStream(body), base, lang);
                return model;
            } catch (RuntimeException e) {
                model.close();
            }
        }
        return null;
    }

    /** Convenience for tests: true if the resource is in the sswap namespace. */
    static boolean isSswap(Resource resource) {
        return resource.isURIResource() && resource.getURI().startsWith(SSWAP_NS);
    }
}
