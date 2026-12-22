// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.vivoweb.webapp.sword.cli.SpikeMainAccess;
import org.vivoweb.webapp.sword.model.Publication;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.service.PublicationDcMapper;
import org.vivoweb.webapp.sword.service.PublicationWebpageWriter;
import org.vivoweb.webapp.sword.sword.AtomXml;
import org.vivoweb.webapp.sword.sword.SwordAdapterFactory;
import org.vivoweb.webapp.sword.sword.SwordException;
import org.vivoweb.webapp.sword.sword.SwordV2ClientAdapter;
import org.vivoweb.webapp.sword.sword.SwordV3ClientAdapter;
import org.vivoweb.webapp.sword.upload.UploadPackage;
import org.vivoweb.webapp.sword.upload.UploadPackageParser;

/** Building blocks: the DC mapping, the Website triples, the adapter factory and safe parsing. */
class UnitTest {
    private final PublicationDcMapper mapper = new PublicationDcMapper();

    @Test
    @DisplayName("Mapping: title falls back to rdfs:label, and absent values are left out")
    void titleFallback() {
        Map<String, List<String>> dc = mapper.map(Publication.builder().label("  Label only  ").build());
        assertEquals(List.of("Label only"), dc.get("title"));
        assertEquals(1, dc.size());
    }

    @Test
    @DisplayName("Mapping: Vitro date precision decides how much of the date is sent")
    void datePrecision() {
        assertEquals("2024", PublicationDcMapper.dateFrom("2024-03-15T00:00:00", Publication.DatePrecision.YEAR));
        assertEquals("2024-03", PublicationDcMapper.dateFrom("2024-03-15T00:00:00", Publication.DatePrecision.YEAR_MONTH));
        assertEquals("2024-03-15", PublicationDcMapper.dateFrom("2024-03-15T00:00:00", Publication.DatePrecision.YEAR_MONTH_DAY));
        assertEquals("2024-03-15", PublicationDcMapper.dateFrom("2024-03-15T10:00:00", Publication.DatePrecision.DATETIME));
        assertEquals("2024-03", PublicationDcMapper.dateFrom("2024-03", null));
        assertNull(PublicationDcMapper.dateFrom("March 2024", null));
        assertEquals(Publication.DatePrecision.YEAR_MONTH,
                Publication.DatePrecision.parse("http://vivoweb.org/ontology/core#yearMonthPrecision"));
    }

    @Test
    @DisplayName("Mapping: a DOI becomes a doi.org URI and anything else is dropped")
    void doi() {
        assertEquals("https://doi.org/10.1234/abc.5", PublicationDcMapper.doiUri("doi:10.1234/abc.5"));
        assertEquals("https://doi.org/10.1234/abc.5", PublicationDcMapper.doiUri("https://dx.doi.org/10.1234/abc.5"));
        assertNull(PublicationDcMapper.doiUri("not a doi"));
    }

    @Test
    @DisplayName("Mapping: rdf:type becomes a simple type label when one is known")
    void typeLabel() {
        assertEquals("Article", PublicationDcMapper.typeLabel("bibo:AcademicArticle"));
        assertEquals("Conference paper", PublicationDcMapper.typeLabel("http://vivoweb.org/ontology/core#ConferencePaper"));
        assertNull(PublicationDcMapper.typeLabel("http://example.org/Unknown"));
    }

    @Test
    @DisplayName("G-15 candidate Website triples link the publication to the item with the endpoint's label")
    void websiteTurtle() {
        PublicationWebpageWriter w = new PublicationWebpageWriter();
        String ttl = w.toTurtle(w.websiteFor("http://localhost:8083/vivo/individual/n1001",
                "http://localhost:4000/handle/123456789/77", "Campus \"Repository\""));
        assertTrue(ttl.contains("<http://localhost:8083/vivo/individual/n1001> obo:ARG_2000028 <http://localhost:8083/vivo/individual/n-vcard-"));
        assertTrue(ttl.contains("vcard:url \"http://localhost:4000/handle/123456789/77\"^^xsd:anyURI"));
        assertTrue(ttl.contains("rdfs:label \"Campus \\\"Repository\\\"\""));
        assertThrows(IllegalArgumentException.class, () -> w.websiteFor("http://x.test/a", "javascript:alert(1)", "x"));
        assertThrows(IllegalArgumentException.class, () -> w.websiteFor("http://x.test/a", "http://x.test/a>b", "x"));
    }

    @Test
    @DisplayName("Adapter factory: v2 gives the JDK client, v3 is a placeholder that refuses, unknown versions fail")
    void factory() {
        SwordEndpointConfig v2 = SwordEndpointConfig.builder().serviceDocumentUrl("http://localhost/sd").build();
        assertInstanceOf(SwordV2ClientAdapter.class, SwordAdapterFactory.forVersion(v2));
        SwordEndpointConfig v3 = SwordEndpointConfig.builder().protocolVersion("v3").build();
        assertInstanceOf(SwordV3ClientAdapter.class, SwordAdapterFactory.forVersion(v3));
        assertThrows(UnsupportedOperationException.class, () -> SwordAdapterFactory.forVersion(v3).listCollections());
        SwordEndpointConfig bad = SwordEndpointConfig.builder().protocolVersion("v9").build();
        assertThrows(IllegalArgumentException.class, () -> SwordAdapterFactory.forVersion(bad));
    }

    @Test
    @DisplayName("XML from the server with a DOCTYPE is refused, so external entities cannot be read")
    void noXxe() {
        String evil = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<service xmlns=\"http://www.w3.org/2007/app\">&e;</service>";
        assertThrows(SwordException.class, () -> AtomXml.collections(evil));
    }

    @Test
    @DisplayName("BS02 uploads are classified by their first bytes, and names are made safe")
    void parser() throws Exception {
        UploadPackageParser p = new UploadPackageParser(1000, SwordEndpointConfig.DEFAULT_ALLOWED_MIME_TYPES);
        assertEquals(UploadPackage.Kind.PDF, p.parse("a.pdf", Fixtures.pdf()).getKind());
        assertEquals(UploadPackage.Kind.METS_ZIP, p.parse("a.zip", Fixtures.zip()).getKind());
        assertEquals("passwd.pdf", UploadPackageParser.safeFilename("../../etc/passwd", UploadPackage.Kind.PDF));
        assertEquals("evil.zip", UploadPackageParser.safeFilename("..\\evil.zip", UploadPackage.Kind.METS_ZIP));
        assertEquals("upload.pdf", UploadPackageParser.safeFilename("", UploadPackage.Kind.PDF));
    }

    @Test
    @DisplayName("Atom entry escapes XML special characters in Dublin Core values")
    void entryEscapes() {
        String e = AtomXml.entry(Map.of("title", List.of("A <b>&</b> \"quoted\" title")));
        assertTrue(e.contains("<dcterms:title>A &lt;b&gt;&amp;&lt;/b&gt; &quot;quoted&quot; title</dcterms:title>"));
    }

    @Test
    @DisplayName("CLI refuses any repository that is not local")
    void cliLocalOnly() {
        Map<String, String> env = new HashMap<>();
        env.put("SWORD_SERVICE_DOCUMENT_URL", "https://demo.dspace.org/server/swordv2/servicedocument");
        env.put("SWORD_USERNAME", "u");
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = SpikeMainAccess.run(new String[] {"service-document"}, env,
                new PrintStream(new ByteArrayOutputStream()), new PrintStream(err, true, StandardCharsets.UTF_8));
        assertEquals(2, code);
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("only talks to a local repository"));
        assertTrue(SpikeMainAccess.isLocal("http://localhost:8080/server/swordv2/servicedocument"));
        assertFalse(SpikeMainAccess.isLocal("http://localhost.evil.example/sd"));
    }
}
