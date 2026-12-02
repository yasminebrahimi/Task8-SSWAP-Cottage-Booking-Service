package fi.jyu.ties4520.cottage.mediator;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import fi.jyu.ties4520.cottage.mediator.alignment.AlignmentStore;
import fi.jyu.ties4520.cottage.mediator.alignment.ServiceAlignment;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Task 8 - stores the alignments confirmed by the user.
 * <ul>
 *   <li>POST (JSON body): save the confirmed input or output alignment of a service;</li>
 *   <li>GET ?serviceUrl=...: return the saved alignment JSON; GET without parameter: list files;</li>
 *   <li>DELETE ?serviceUrl=...: forget the alignment (the next search will propose it again).</li>
 * </ul>
 */
public class AlignmentServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final ObjectMapper JSON = new ObjectMapper();

    private transient AlignmentStore store;

    @Override
    public void init() {
        store = new AlignmentStore();
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        prepare(response);
        try {
            JsonNode body = JSON.readTree(request.getReader());
            String serviceUrl = text(body, "serviceUrl");
            String stageName = text(body, "stage");
            if (serviceUrl.isEmpty() || !(stageName.equals("input") || stageName.equals("output"))) {
                writeError(response, 400, "serviceUrl and stage (input/output) are required.");
                return;
            }
            URI.create(serviceUrl);

            ServiceAlignment alignment = store.load(serviceUrl);
            if (alignment == null) {
                alignment = new ServiceAlignment();
                alignment.serviceUrl = serviceUrl;
            }
            if (body.hasNonNull("threshold")) {
                alignment.threshold = body.get("threshold").asDouble();
            }
            for (JsonNode source : body.path("ontologySources")) {
                if (!alignment.ontologySources.contains(source.asText())) {
                    alignment.ontologySources.add(source.asText());
                }
            }

            ServiceAlignment.Stage stage = new ServiceAlignment.Stage();
            stage.confirmed = true;
            stage.anchor = text(body, "anchor");
            for (JsonNode c : body.path("classes")) {
                ServiceAlignment.ClassMapping cm = new ServiceAlignment.ClassMapping();
                cm.local = text(c, "local");
                cm.remote = c.hasNonNull("remote") ? c.get("remote").asText() : null;
                cm.score = c.path("score").asDouble();
                stage.classes.add(cm);
            }
            for (JsonNode m : body.path("mappings")) {
                ServiceAlignment.Mapping mapping = new ServiceAlignment.Mapping();
                mapping.local = text(m, "local");
                List<String> path = new ArrayList<>();
                for (JsonNode step : m.path("remotePath")) {
                    path.add(step.asText());
                }
                mapping.remotePath = path;
                mapping.remoteDatatype = m.hasNonNull("remoteDatatype") ? m.get("remoteDatatype").asText() : null;
                mapping.remoteKind = m.hasNonNull("remoteKind") ? m.get("remoteKind").asText() : null;
                mapping.display = m.hasNonNull("display") ? m.get("display").asText() : null;
                mapping.score = m.path("score").asDouble();
                mapping.automatic = m.path("automatic").asBoolean();
                stage.mappings.add(mapping);
            }
            if (stageName.equals("input")) {
                alignment.input = stage;
            } else {
                alignment.output = stage;
            }
            store.save(alignment);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("stage", stageName);
            result.put("file", store.jsonFile(serviceUrl).getFileName().toString());
            result.put("rdfFile", store.rdfFile(serviceUrl).getFileName().toString());
            response.getWriter().write(JSON.writeValueAsString(result));
        } catch (IOException | RuntimeException e) {
            log("Could not save alignment", e);
            writeError(response, 400, "Could not save the alignment: " + e.getMessage());
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        prepare(response);
        String serviceUrl = request.getParameter("serviceUrl");
        if (serviceUrl == null || serviceUrl.isBlank()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("directory", store.directory().toString());
            result.put("files", store.list());
            response.getWriter().write(JSON.writeValueAsString(result));
            return;
        }
        String raw = store.loadRaw(serviceUrl.trim());
        if (raw == null) {
            writeError(response, 404, "No alignment saved for this service yet.");
            return;
        }
        response.getWriter().write(raw);
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        prepare(response);
        String serviceUrl = request.getParameter("serviceUrl");
        if (serviceUrl == null || serviceUrl.isBlank()) {
            writeError(response, 400, "serviceUrl is required.");
            return;
        }
        boolean deleted = store.delete(serviceUrl.trim());
        response.getWriter().write("{\"success\":true,\"deleted\":" + deleted + "}");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText().trim();
    }

    private static void prepare(HttpServletResponse response) {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.setHeader("Cache-Control", "no-store");
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.getWriter().write(JSON.writeValueAsString(Map.of("success", false, "error", message)));
    }
}
