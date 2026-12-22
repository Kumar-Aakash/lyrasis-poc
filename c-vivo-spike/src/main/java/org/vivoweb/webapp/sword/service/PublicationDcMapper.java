// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.vivoweb.webapp.sword.model.Publication;

/**
 * The hard-coded VIVO to Dublin Core mapping for PDF deposits (TechSpec V1 table):
 * bibo:title (fallback rdfs:label) to title, authors to creator, date by precision to date,
 * bibo:doi to identifier, bibo:abstract to description, rdf:type to type.
 * A term is left out when VIVO has no value, rather than sent empty.
 */
public final class PublicationDcMapper {
    private static final String BIBO = "http://purl.org/ontology/bibo/";
    private static final String VIVO = "http://vivoweb.org/ontology/core#";
    private static final Map<String, String> TYPE_LABELS;

    static {
        Map<String, String> m = new HashMap<>();
        m.put(BIBO + "Article", "Article");
        m.put(BIBO + "AcademicArticle", "Article");
        m.put(BIBO + "Book", "Book");
        m.put(BIBO + "Chapter", "Book chapter");
        m.put(BIBO + "Thesis", "Thesis");
        m.put(BIBO + "Report", "Technical Report");
        m.put(VIVO + "ConferencePaper", "Conference paper");
        m.put(VIVO + "Dataset", "Dataset");
        TYPE_LABELS = Collections.unmodifiableMap(m);
    }

    public Map<String, List<String>> map(Publication p) {
        Map<String, List<String>> dc = new LinkedHashMap<>();
        put(dc, "title", titleFrom(p));
        for (String a : p.getAuthors()) {
            put(dc, "creator", a);
        }
        put(dc, "date", dateFrom(p.getDateTime(), p.getDatePrecision()));
        put(dc, "identifier", doiUri(p.getDoi()));
        put(dc, "description", p.getAbstractText());
        put(dc, "type", typeLabel(p.getTypeUri()));
        return dc;
    }

    /** bibo:title, falling back to rdfs:label. */
    public String titleFrom(Publication p) {
        String t = clean(p.getTitle());
        return t != null ? t : clean(p.getLabel());
    }

    /** Cuts a Vitro xsd:dateTime ("2024-03-15T00:00:00") down to the stated precision. */
    public static String dateFrom(String dateTime, Publication.DatePrecision precision) {
        String d = clean(dateTime);
        if (d == null) {
            return null;
        }
        if (!d.matches("\\d{4}(-\\d{2}(-\\d{2}(T.*)?)?)?")) {
            return null;
        }
        Publication.DatePrecision pr = precision == null ? guess(d) : precision;
        switch (pr) {
            case YEAR: return d.substring(0, 4);
            case YEAR_MONTH: return d.length() >= 7 ? d.substring(0, 7) : d.substring(0, 4);
            case YEAR_MONTH_DAY:
            case DATETIME:
            default: return d.length() >= 10 ? d.substring(0, 10) : d;
        }
    }

    private static Publication.DatePrecision guess(String d) {
        if (d.length() == 4) {
            return Publication.DatePrecision.YEAR;
        }
        return d.length() == 7 ? Publication.DatePrecision.YEAR_MONTH : Publication.DatePrecision.YEAR_MONTH_DAY;
    }

    /** A bare DOI (or doi:...) becomes https://doi.org/...; anything that is not a DOI is dropped. */
    public static String doiUri(String doi) {
        String d = clean(doi);
        if (d == null) {
            return null;
        }
        String lower = d.toLowerCase(Locale.ROOT);
        for (String prefix : new String[] {"https://doi.org/", "http://doi.org/", "https://dx.doi.org/", "http://dx.doi.org/", "doi:"}) {
            if (lower.startsWith(prefix)) {
                d = d.substring(prefix.length());
                break;
            }
        }
        if (!d.matches("10\\.\\d{4,9}/\\S+")) {
            return null;
        }
        return "https://doi.org/" + d;
    }

    public static String typeLabel(String typeUri) {
        return typeUri == null ? null : TYPE_LABELS.get(expand(typeUri.trim()));
    }

    private static String expand(String t) {
        if (t.startsWith("bibo:")) {
            return BIBO + t.substring(5);
        }
        if (t.startsWith("vivo:")) {
            return VIVO + t.substring(5);
        }
        return t;
    }

    private static void put(Map<String, List<String>> dc, String term, String value) {
        String v = clean(value);
        if (v != null) {
            dc.computeIfAbsent(term, k -> new ArrayList<>()).add(v);
        }
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim().replaceAll("\\s+", " ");
        return t.isEmpty() ? null : t;
    }
}
