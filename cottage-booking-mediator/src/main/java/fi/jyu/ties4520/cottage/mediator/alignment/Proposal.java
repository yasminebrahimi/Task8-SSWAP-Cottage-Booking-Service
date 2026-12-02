package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Automatically created alignment that the user must confirm in the Mediator UI.
 * Converted to a plain Map so that it can be written as JSON with Jackson.
 */
public record Proposal(
        String stage,
        String serviceUrl,
        double threshold,
        String anchor,
        List<String> anchorOptions,
        List<ServiceAlignment.ClassMapping> classes,
        List<Matcher.Row> rows,
        List<RemoteTerm> candidates,
        List<String> ontologySources) {

    public Map<String, Object> toJson() {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("stage", stage);
        json.put("serviceUrl", serviceUrl);
        json.put("threshold", threshold);
        json.put("anchor", anchor);
        json.put("anchorDisplay", anchor == null || anchor.isEmpty() ? "(the sswap:Object itself)"
                : RemoteTerm.localName(anchor));
        json.put("anchorOptions", anchorOptions);
        json.put("ontologySources", ontologySources);

        List<Map<String, Object>> classJson = new ArrayList<>();
        for (ServiceAlignment.ClassMapping cm : classes) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("local", cm.local);
            c.put("remote", cm.remote);
            c.put("remoteDisplay", cm.remote == null ? null : RemoteTerm.localName(cm.remote));
            c.put("score", cm.score);
            classJson.add(c);
        }
        json.put("classes", classJson);

        List<Map<String, Object>> candidateJson = new ArrayList<>();
        for (RemoteTerm term : candidates) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("key", term.key());
            c.put("display", term.display());
            c.put("path", term.path());
            c.put("kind", term.kind().name());
            c.put("datatype", term.datatype());
            c.put("label", term.label());
            c.put("inData", term.inData());
            candidateJson.add(c);
        }
        json.put("candidates", candidateJson);

        List<Map<String, Object>> rowJson = new ArrayList<>();
        for (Matcher.Row row : rows) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("local", row.local().key());
            r.put("localLabel", row.local().label());
            r.put("localKind", row.local().kind().name());
            r.put("belowThreshold", row.belowThreshold(threshold));
            if (row.proposed() != null) {
                r.put("proposed", row.proposed().term().key());
                r.put("proposedDisplay", row.proposed().term().display());
                r.put("score", row.proposed().score().total());
                r.put("scoreName", row.proposed().score().name());
                r.put("scoreToken", row.proposed().score().token());
                r.put("scoreType", row.proposed().score().type());
            } else {
                r.put("proposed", null);
                r.put("score", 0.0);
            }
            Map<String, Double> optionScores = new LinkedHashMap<>();
            for (Matcher.Option option : row.options()) {
                optionScores.put(option.term().key(), option.score().total());
            }
            r.put("optionScores", optionScores);
            rowJson.add(r);
        }
        json.put("rows", rowJson);
        return json;
    }
}
