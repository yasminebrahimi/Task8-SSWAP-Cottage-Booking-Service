package fi.jyu.ties4520.cottage.fake;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Task 8 - "fake" remote Cottage booking service that imitates the SSWAP service
 * of another team. One servlet instance per team (init-param "team", e.g. group06):
 * <ul>
 *   <li>GET  -> returns the other team's RDG (WEB-INF/data/{team}/RDG.ttl)</li>
 *   <li>POST -> accepts a RIG and returns the other team's example RRG (WEB-INF/data/{team}/RRG.ttl)</li>
 * </ul>
 * The received RIG is kept in memory so it can be inspected at ?lastRig.
 */
public class FakeServiceServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String TURTLE = "text/turtle; charset=UTF-8";

    private String team = "group06";
    private volatile String lastRig = "(no RIG received yet)";
    private volatile String lastRigTime = "";

    @Override
    public void init() {
        String configured = getInitParameter("team");
        if (configured != null && !configured.isBlank()) {
            team = configured.trim();
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getParameter("lastRig") != null) {
            response.setContentType("text/plain; charset=UTF-8");
            response.getWriter().write("# Last RIG received " + lastRigTime + "\n" + lastRig);
            return;
        }
        send(response, "/WEB-INF/data/" + team + "/RDG.ttl");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try (InputStream in = request.getInputStream()) {
            lastRig = new String(in.readNBytes(2 * 1024 * 1024), StandardCharsets.UTF_8);
            lastRigTime = LocalDateTime.now().toString();
        }
        log("Received RIG (" + lastRig.length() + " chars), returning the " + team + " example RRG");
        send(response, "/WEB-INF/data/" + team + "/RRG.ttl");
    }

    private void send(HttpServletResponse response, String resource) throws IOException {
        try (InputStream in = getServletContext().getResourceAsStream(resource)) {
            if (in == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND, resource + " not found");
                return;
            }
            response.setContentType(TURTLE);
            response.setHeader("Cache-Control", "no-store");
            try (OutputStream out = response.getOutputStream()) {
                in.transferTo(out);
            }
        }
    }
}
