package fi.jyu.ties4520.cottage.mediator.alignment;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * Saves every alignment to its own files (one pair per remote service):
 * <ul>
 *   <li>{@code <service>.json} - full alignment used by the Mediator;</li>
 *   <li>{@code <service>.rdf} - the same correspondences in the Alignment API
 *       RDF format (cells with entity1, entity2, relation "=" and measure).</li>
 * </ul>
 * Directory: env ALIGNMENT_DIR, otherwise {catalina.base}/alignments.
 */
public final class AlignmentStore {

    private static final String ALIGN_NS = "http://knowledgeweb.semanticweb.org/heterogeneity/alignment#";

    private final Path directory;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public AlignmentStore() {
        this(defaultDirectory());
    }

    public AlignmentStore(Path directory) {
        this.directory = directory;
    }

    public static Path defaultDirectory() {
        String env = System.getenv("ALIGNMENT_DIR");
        if (env != null && !env.isBlank()) {
            return Paths.get(env);
        }
        String base = System.getProperty("catalina.base");
        if (base != null && !base.isBlank()) {
            return Paths.get(base, "alignments");
        }
        return Paths.get(System.getProperty("java.io.tmpdir"), "alignments");
    }

    public Path directory() {
        return directory;
    }

    /** File name derived from the service URL, e.g. localhost_8080_fake-cottage-service_CottageBookingService. */
    public static String fileStem(String serviceUrl) {
        String stem = serviceUrl.replaceFirst("^[a-zA-Z]+://", "")
                .replaceAll("[^A-Za-z0-9._-]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");
        if (stem.length() > 120) {
            stem = stem.substring(0, 120);
        }
        return stem.isEmpty() ? "service" : stem;
    }

    public Path jsonFile(String serviceUrl) {
        return directory.resolve(fileStem(serviceUrl) + ".json");
    }

    public Path rdfFile(String serviceUrl) {
        return directory.resolve(fileStem(serviceUrl) + ".rdf");
    }

    public synchronized ServiceAlignment load(String serviceUrl) {
        Path file = jsonFile(serviceUrl);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return mapper.readValue(file.toFile(), ServiceAlignment.class);
        } catch (IOException e) {
            return null;
        }
    }

    public synchronized String loadRaw(String serviceUrl) throws IOException {
        Path file = jsonFile(serviceUrl);
        return Files.isRegularFile(file) ? Files.readString(file) : null;
    }

    public synchronized void save(ServiceAlignment alignment) throws IOException {
        Files.createDirectories(directory);
        String now = OffsetDateTime.now().toString();
        if (alignment.created == null) {
            alignment.created = now;
        }
        alignment.updated = now;
        mapper.writeValue(jsonFile(alignment.serviceUrl).toFile(), alignment);
        writeAlignmentRdf(alignment);
    }

    public synchronized boolean delete(String serviceUrl) throws IOException {
        boolean a = Files.deleteIfExists(jsonFile(serviceUrl));
        boolean b = Files.deleteIfExists(rdfFile(serviceUrl));
        return a || b;
    }

    public synchronized List<String> list() throws IOException {
        List<String> names = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return names;
        }
        try (Stream<Path> files = Files.list(directory)) {
            files.map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".json")
                            || n.toLowerCase(Locale.ROOT).endsWith(".rdf"))
                    .sorted()
                    .forEach(names::add);
        }
        return names;
    }

    private void writeAlignmentRdf(ServiceAlignment alignment) throws IOException {
        Model model = ModelFactory.createDefaultModel();
        model.setNsPrefix("align", ALIGN_NS);
        model.setNsPrefix("rdfs", RDFS.getURI());
        Property xml = model.createProperty(ALIGN_NS, "xml");
        Property level = model.createProperty(ALIGN_NS, "level");
        Property type = model.createProperty(ALIGN_NS, "type");
        Property onto1 = model.createProperty(ALIGN_NS, "onto1");
        Property onto2 = model.createProperty(ALIGN_NS, "onto2");
        Property map = model.createProperty(ALIGN_NS, "map");
        Property entity1 = model.createProperty(ALIGN_NS, "entity1");
        Property entity2 = model.createProperty(ALIGN_NS, "entity2");
        Property relation = model.createProperty(ALIGN_NS, "relation");
        Property measure = model.createProperty(ALIGN_NS, "measure");

        Resource root = model.createResource()
                .addProperty(RDF.type, model.createResource(ALIGN_NS + "Alignment"))
                .addProperty(xml, "yes")
                .addProperty(level, "0")
                .addProperty(type, "11")
                .addProperty(onto1, model.createResource(LocalTerm.BOOKING_NS.replace("#", "")))
                .addProperty(onto2, alignment.serviceUrl)
                .addProperty(RDFS.comment, "Alignment created by the Cottage Booking Mediator ("
                        + alignment.method + "); updated " + alignment.updated);

        addCells(model, root, alignment.input, "input", map, entity1, entity2, relation, measure);
        addCells(model, root, alignment.output, "output", map, entity1, entity2, relation, measure);
        for (ServiceAlignment.ClassMapping cm : alignment.input.classes) {
            addClassCell(model, root, cm, map, entity1, entity2, relation, measure);
        }
        for (ServiceAlignment.ClassMapping cm : alignment.output.classes) {
            addClassCell(model, root, cm, map, entity1, entity2, relation, measure);
        }

        try (OutputStream out = Files.newOutputStream(rdfFile(alignment.serviceUrl))) {
            RDFDataMgr.write(out, model, Lang.RDFXML);
        }
    }

    private static void addCells(Model model, Resource root, ServiceAlignment.Stage stage, String stageName,
            Property map, Property entity1, Property entity2, Property relation, Property measure) {
        for (ServiceAlignment.Mapping mapping : stage.mappings) {
            if (!mapping.isMapped()) {
                continue;
            }
            Resource cell = model.createResource()
                    .addProperty(RDF.type, model.createResource(ALIGN_NS + "Cell"))
                    .addProperty(entity1, model.createResource(LocalTerm.BOOKING_NS + mapping.local))
                    .addProperty(entity2, model.createResource(mapping.remotePath.get(mapping.remotePath.size() - 1)))
                    .addProperty(relation, "=")
                    .addLiteral(measure, mapping.score);
            String comment = stageName + (mapping.automatic ? ", automatic" : ", confirmed manually");
            if (mapping.remotePath.size() > 1) {
                comment += ", property path: " + String.join(" / ", mapping.remotePath);
            }
            cell.addProperty(RDFS.comment, comment);
            root.addProperty(map, cell);
        }
    }

    private static void addClassCell(Model model, Resource root, ServiceAlignment.ClassMapping cm,
            Property map, Property entity1, Property entity2, Property relation, Property measure) {
        if (cm.remote == null) {
            return;
        }
        Resource cell = model.createResource()
                .addProperty(RDF.type, model.createResource(ALIGN_NS + "Cell"))
                .addProperty(entity1, model.createResource(LocalTerm.BOOKING_NS + cm.local))
                .addProperty(entity2, model.createResource(cm.remote))
                .addProperty(relation, "=")
                .addLiteral(measure, cm.score)
                .addProperty(RDFS.comment, "class");
        root.addProperty(map, cell);
    }
}
