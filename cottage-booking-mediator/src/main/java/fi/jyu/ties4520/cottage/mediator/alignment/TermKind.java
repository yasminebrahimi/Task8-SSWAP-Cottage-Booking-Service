package fi.jyu.ties4520.cottage.mediator.alignment;

import java.util.Locale;

/** Coarse value category of a term, used by the datatype part of the similarity measure. */
public enum TermKind {
    INTEGER, TEXT, DATE, URI, RESOURCE, UNKNOWN;

    /** Maps an XSD datatype URI (or null for a resource) to a kind. */
    public static TermKind fromDatatype(String datatypeUri) {
        if (datatypeUri == null || datatypeUri.isBlank()) {
            return UNKNOWN;
        }
        String local = datatypeUri.substring(Math.max(datatypeUri.lastIndexOf('#'),
                datatypeUri.lastIndexOf('/')) + 1).toLowerCase(Locale.ROOT);
        return switch (local) {
            case "integer", "int", "long", "short", "byte", "positiveinteger", "nonnegativeinteger",
                    "negativeinteger", "nonpositiveinteger", "unsignedint", "unsignedlong",
                    "unsignedshort", "decimal", "double", "float" -> INTEGER;
            case "string", "normalizedstring", "token", "langstring", "plainliteral", "literal" -> TEXT;
            case "date", "datetime", "datetimestamp", "gyearmonth" -> DATE;
            case "anyuri" -> URI;
            default -> UNKNOWN;
        };
    }

    /** Compatibility of two kinds in [0,1]. */
    public static double compatibility(TermKind a, TermKind b) {
        if (a == UNKNOWN || b == UNKNOWN) {
            return 0.5;
        }
        if (a == b) {
            return 1.0;
        }
        // Dates and URIs are often transported as plain strings.
        if ((a == TEXT && (b == DATE || b == URI)) || (b == TEXT && (a == DATE || a == URI))) {
            return 0.8;
        }
        if ((a == URI && b == RESOURCE) || (a == RESOURCE && b == URI)) {
            return 0.6;
        }
        return 0.1;
    }
}
