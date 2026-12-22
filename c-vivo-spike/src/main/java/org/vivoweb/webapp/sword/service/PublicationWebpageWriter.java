// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import java.net.URI;
import java.util.UUID;

/**
 * Writes the "Website" that links a VIVO publication to its new repository item.
 *
 * <p>This is a candidate only. TechSpec V1 says the real triples must come from Vitro's
 * AddEditWebpageFormGenerator and calls the exact shape Gap G-15. The spike prints the shape
 * the spec describes (publication obo:ARG_2000028 a vcard node, vcard:hasURL a vcard:URL with
 * vcard:url and rdfs:label) so a VIVO developer can compare it with what Vitro writes.
 * See docs/gap-notes/V1-G-15-website-triples.md.
 */
public final class PublicationWebpageWriter {

    /** The two values the Website form takes: URL and Webpage Name. */
    public static final class WebsiteLink {
        private final String publicationUri;
        private final String url;
        private final String label;

        WebsiteLink(String publicationUri, String url, String label) {
            this.publicationUri = publicationUri;
            this.url = url;
            this.label = label;
        }

        public String getPublicationUri() { return publicationUri; }
        public String getUrl() { return url; }
        public String getLabel() { return label; }
    }

    public WebsiteLink websiteFor(String publicationUri, String itemUri, String websiteLinkText) {
        return new WebsiteLink(checkIri(publicationUri), checkIri(itemUri), websiteLinkText);
    }

    /** Turtle for review (Gap G-15). New node IRIs reuse the publication's namespace. */
    public String toTurtle(WebsiteLink w) {
        String ns = w.getPublicationUri().substring(0, w.getPublicationUri().lastIndexOf('/') + 1);
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String kind = ns + "n-vcard-" + id;
        String url = ns + "n-url-" + id;
        StringBuilder sb = new StringBuilder();
        sb.append("# Candidate only. Gap G-15: confirm against Vitro's AddEditWebpageFormGenerator.\n");
        sb.append("@prefix obo:   <http://purl.obolibrary.org/obo/> .\n");
        sb.append("@prefix vcard: <http://www.w3.org/2006/vcard/ns#> .\n");
        sb.append("@prefix rdfs:  <http://www.w3.org/2000/01/rdf-schema#> .\n");
        sb.append("@prefix xsd:   <http://www.w3.org/2001/XMLSchema#> .\n");
        sb.append("@prefix vivo:  <http://vivoweb.org/ontology/core#> .\n\n");
        sb.append('<').append(w.getPublicationUri()).append("> obo:ARG_2000028 <").append(kind).append("> .\n");
        sb.append('<').append(kind).append("> a vcard:Kind ;\n");
        sb.append("    obo:ARG_2000029 <").append(w.getPublicationUri()).append("> ;\n");
        sb.append("    vcard:hasURL <").append(url).append("> .\n");
        sb.append('<').append(url).append("> a vcard:URL ;\n");
        sb.append("    vcard:url \"").append(literal(w.getUrl())).append("\"^^xsd:anyURI ;\n");
        sb.append("    rdfs:label \"").append(literal(w.getLabel() == null ? "" : w.getLabel())).append("\" ;\n");
        sb.append("    vivo:rank 1 .\n");
        return sb.toString();
    }

    private static String checkIri(String iri) {
        if (iri == null) {
            throw new IllegalArgumentException("IRI is missing");
        }
        URI u = URI.create(iri.trim());
        if (!("http".equals(u.getScheme()) || "https".equals(u.getScheme())) || u.getHost() == null) {
            throw new IllegalArgumentException("Not an http(s) IRI: " + iri);
        }
        if (iri.matches(".*[\\s<>\"{}|\\\\^`].*")) {
            throw new IllegalArgumentException("IRI has characters Turtle cannot carry: " + iri);
        }
        return iri.trim();
    }

    private static String literal(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
