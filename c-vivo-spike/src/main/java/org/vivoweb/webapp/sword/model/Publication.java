// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The few facts the spike reads from an existing VIVO publication individual.
 * In VIVO these come from bibo:title / rdfs:label, the vivo:Authorship nodes, the
 * vivo:dateTimeValue node, bibo:doi, bibo:abstract and rdf:type. The spike takes them
 * from the command line instead of a triple store.
 */
public final class Publication {

    /** Vitro date precisions (vivo:yearPrecision and so on). */
    public enum DatePrecision {
        YEAR, YEAR_MONTH, YEAR_MONTH_DAY, DATETIME;

        public static DatePrecision parse(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            String v = value.trim().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
            if (v.endsWith("#yearprecision") || v.equals("year")) {
                return YEAR;
            }
            if (v.endsWith("#yearmonthprecision") || v.equals("year-month")) {
                return YEAR_MONTH;
            }
            if (v.endsWith("#yearmonthdayprecision") || v.equals("year-month-day") || v.equals("day")) {
                return YEAR_MONTH_DAY;
            }
            if (v.endsWith("#yearmonthdaytimeprecision") || v.equals("datetime")) {
                return DATETIME;
            }
            throw new IllegalArgumentException("Unknown date precision: " + value);
        }
    }

    private final String uri;
    private final String title;
    private final String label;
    private final List<String> authors;
    private final String dateTime;
    private final DatePrecision datePrecision;
    private final String doi;
    private final String abstractText;
    private final String typeUri;

    private Publication(Builder b) {
        this.uri = b.uri;
        this.title = b.title;
        this.label = b.label;
        this.authors = Collections.unmodifiableList(new ArrayList<>(b.authors));
        this.dateTime = b.dateTime;
        this.datePrecision = b.datePrecision;
        this.doi = b.doi;
        this.abstractText = b.abstractText;
        this.typeUri = b.typeUri;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getUri() { return uri; }
    public String getTitle() { return title; }
    public String getLabel() { return label; }
    public List<String> getAuthors() { return authors; }
    public String getDateTime() { return dateTime; }
    public DatePrecision getDatePrecision() { return datePrecision; }
    public String getDoi() { return doi; }
    public String getAbstractText() { return abstractText; }
    public String getTypeUri() { return typeUri; }

    public static final class Builder {
        private String uri;
        private String title;
        private String label;
        private final List<String> authors = new ArrayList<>();
        private String dateTime;
        private DatePrecision datePrecision;
        private String doi;
        private String abstractText;
        private String typeUri;

        public Builder uri(String v) { this.uri = v; return this; }
        public Builder title(String v) { this.title = v; return this; }
        public Builder label(String v) { this.label = v; return this; }
        public Builder author(String v) { if (v != null) { this.authors.add(v); } return this; }
        public Builder authors(List<String> v) { if (v != null) { this.authors.addAll(v); } return this; }
        public Builder dateTime(String v) { this.dateTime = v; return this; }
        public Builder datePrecision(DatePrecision v) { this.datePrecision = v; return this; }
        public Builder doi(String v) { this.doi = v; return this; }
        public Builder abstractText(String v) { this.abstractText = v; return this; }
        public Builder typeUri(String v) { this.typeUri = v; return this; }

        public Publication build() {
            return new Publication(this);
        }
    }
}
