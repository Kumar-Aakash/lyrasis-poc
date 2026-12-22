// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.service.DepositFailedException;
import org.vivoweb.webapp.sword.service.DepositOutcome;
import org.vivoweb.webapp.sword.service.PublicationWebpageWriter;
import org.vivoweb.webapp.sword.sword.SwordCollection;
import org.vivoweb.webapp.sword.upload.UploadPackageParser;

/** TechSpec V1 v0.6 behaviour and error scenarios, against an in-process stub server. */
class SwordDepositScenariosTest {

    @Test
    @DisplayName("BS01 retrieves the Service Document and lists its collections for selection")
    void bs01ListsCollections() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            List<SwordCollection> cols = Fixtures.service(Fixtures.config(s), new ArrayList<>()).collections();
            assertEquals(2, cols.size());
            assertEquals("Faculty papers", cols.get(0).getTitle());
            assertEquals(s.base() + "/col/papers", cols.get(0).getHref());
            assertTrue(cols.get(0).acceptsPackaging("http://purl.org/net/sword/package/METSDSpaceSIP"));
            assertTrue(s.requests.get(0).header("Authorization").startsWith("Basic "));
        }
    }

    @Test
    @DisplayName("BS03 PDF deposit sends Dublin Core entry, then the file, then completes, and returns the Website")
    void bs03PdfDeposit() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            List<String> audit = new ArrayList<>();
            DepositOutcome o = Fixtures.service(Fixtures.config(s), audit)
                    .deposit("researcher1", Fixtures.raoPaper(), null, "Rao paper (draft).pdf", Fixtures.pdf());

            List<StubSwordServer.Recorded> r = s.requestsExceptServiceDocument();
            assertEquals(3, r.size());
            assertEquals("POST /col/papers", r.get(0).method + " " + r.get(0).path);
            assertEquals("true", r.get(0).header("In-Progress"));
            String entry = r.get(0).bodyText();
            assertTrue(entry.contains("<dcterms:title>Tidal marsh field notes, 1971-1979: a reading</dcterms:title>"));
            assertTrue(entry.contains("<dcterms:creator>Rao, Meera (fictional)</dcterms:creator>"));
            assertTrue(entry.contains("<dcterms:creator>Okafor, Daniel (fictional)</dcterms:creator>"));
            assertTrue(entry.contains("<dcterms:date>2024-03</dcterms:date>"));
            assertTrue(entry.contains("<dcterms:identifier>https://doi.org/10.99999/fictional.2024.001</dcterms:identifier>"));
            assertTrue(entry.contains("<dcterms:type>Article</dcterms:type>"));

            assertEquals("POST /edit-media/7", r.get(1).method + " " + r.get(1).path);
            assertEquals("application/pdf", r.get(1).header("Content-Type"));
            assertEquals("attachment; filename=Rao_paper__draft_.pdf", r.get(1).header("Content-Disposition"));
            assertEquals(UploadPackageParser.md5Hex(Fixtures.pdf()), r.get(1).header("Content-MD5"));
            assertEquals("http://purl.org/net/sword/package/Binary", r.get(1).header("Packaging"));

            assertEquals("POST /edit/7", r.get(2).method + " " + r.get(2).path);
            assertEquals("false", r.get(2).header("In-Progress"));

            assertEquals(DepositOutcome.Status.DEPOSITED, o.getStatus());
            assertEquals("http://localhost:4000/handle/123456789/77", o.getResult().getItemUri());
            PublicationWebpageWriter.WebsiteLink w = o.getWebsite();
            assertEquals("http://localhost:8083/vivo/individual/n1001", w.getPublicationUri());
            assertEquals("http://localhost:4000/handle/123456789/77", w.getUrl());
            assertEquals("Campus Repository", w.getLabel());
        }
    }

    @Test
    @DisplayName("BS03 logs timestamp, depositing user, target collection, status and IR item URI")
    void bs03AuditLine() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            List<String> audit = new ArrayList<>();
            Fixtures.service(Fixtures.config(s), audit)
                    .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf());
            assertEquals(1, audit.size());
            String line = audit.get(0);
            assertTrue(line.matches(".*timestamp=\"\\d{4}-\\d{2}-\\d{2}T.*"), line);
            assertTrue(line.contains("user=\"researcher1\""));
            assertTrue(line.contains("collection=\"" + s.base() + "/col/papers\""));
            assertTrue(line.contains("status=\"deposited\""));
            assertTrue(line.contains("item=\"http://localhost:4000/handle/123456789/77\""));
            assertFalse(line.contains(Fixtures.PASSWORD));
        }
    }

    @Test
    @DisplayName("BS03 METS ZIP deposit is one package POST with METS packaging and no injected metadata")
    void bs03MetsZip() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /col/papers", 201, Fixtures.receipt("{base}/edit/8", "{base}/edit-media/8",
                    "http://localhost:4000/handle/123456789/78"));
            DepositOutcome o = Fixtures.service(Fixtures.config(s), new ArrayList<>())
                    .deposit("researcher1", Fixtures.raoPaper(), null, "sip.zip", Fixtures.zip());
            List<StubSwordServer.Recorded> r = s.requestsExceptServiceDocument();
            assertEquals(1, r.size());
            assertEquals("application/zip", r.get(0).header("Content-Type"));
            assertEquals("http://purl.org/net/sword/package/METSDSpaceSIP", r.get(0).header("Packaging"));
            assertEquals("false", r.get(0).header("In-Progress"));
            assertFalse(r.get(0).bodyText().contains("dcterms"));
            assertEquals("http://localhost:4000/handle/123456789/78", o.getResult().getItemUri());
        }
    }

    @Test
    @DisplayName("BS03 in-progress receipt tells the user it is pending IR review and adds no Website")
    void bs03Pending() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /edit/7", 202, Fixtures.receipt("{base}/edit/7", "{base}/edit-media/7", null));
            List<String> audit = new ArrayList<>();
            DepositOutcome o = Fixtures.service(Fixtures.config(s), audit)
                    .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf());
            assertEquals(DepositOutcome.Status.PENDING, o.getStatus());
            assertEquals("Deposit submitted, pending IR review.", o.getMessage());
            assertNull(o.getWebsite());
            assertTrue(audit.get(0).contains("status=\"pending\""));
            assertTrue(audit.get(0).contains("statement.atom"));
        }
    }

    @Test
    @DisplayName("BS02 a PDF without title or label is deposited as the file alone, as in the spec sample")
    void bs02NoTitleFileOnly() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /col/papers", 201, Fixtures.receipt("{base}/edit/9", "{base}/edit-media/9",
                    "http://localhost:4000/handle/123456789/79"));
            org.vivoweb.webapp.sword.model.Publication untitled = org.vivoweb.webapp.sword.model.Publication.builder()
                    .uri("http://localhost:8083/vivo/individual/n1002").author("Rao, Meera (fictional)").build();
            Fixtures.service(Fixtures.config(s), new ArrayList<>())
                    .deposit("researcher1", untitled, null, "paper.pdf", Fixtures.pdf());
            List<StubSwordServer.Recorded> r = s.requestsExceptServiceDocument();
            assertEquals(1, r.size());
            assertEquals("application/pdf", r.get(0).header("Content-Type"));
        }
    }

    @Test
    @DisplayName("ES01 a disabled endpoint refuses before any request is sent")
    void es01Disabled() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            SwordEndpointConfig off = SwordEndpointConfig.builder().serviceDocumentUrl(s.base() + "/sd")
                    .username("u").password(Fixtures.PASSWORD).enabled(false).build();
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(off, new ArrayList<>())
                            .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf()));
            assertEquals(DepositFailedException.Kind.DISABLED, e.getKind());
            assertThrows(DepositFailedException.class, () -> Fixtures.service(off, new ArrayList<>()).collections());
            assertTrue(s.requests.isEmpty());
        }
    }

    @Test
    @DisplayName("ES01 an endpoint with no username counts as not configured")
    void es01NoUser() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            SwordEndpointConfig noUser = SwordEndpointConfig.builder().serviceDocumentUrl(s.base() + "/sd").build();
            assertFalse(noUser.isUsable());
            assertThrows(DepositFailedException.class, () -> Fixtures.service(noUser, new ArrayList<>()).collections());
            assertTrue(s.requests.isEmpty());
        }
    }

    @Test
    @DisplayName("ES02 IR error shows the HTTP status and SWORD summary, and the audit log keeps the full body")
    void es02IrError() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /col/papers", 400, Fixtures.SWORD_ERROR);
            List<String> audit = new ArrayList<>();
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), audit)
                            .deposit("researcher1", Fixtures.raoPaper(), null, "sip.zip", Fixtures.zip()));
            assertEquals(DepositFailedException.Kind.IR_ERROR, e.getKind());
            assertEquals("The repository refused the deposit (HTTP 400). Package could not be unpacked", e.getUserMessage());
            assertTrue(audit.get(0).contains("status=\"ir-error\""));
            assertTrue(audit.get(0).contains("stack trace line 1\\nline 2"), "full body, newlines escaped");
        }
    }

    @Test
    @DisplayName("ES02 a failure after the entry step deletes the half-made item")
    void es02CleanupAfterPartialDeposit() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /edit-media/7", 500, "server exploded");
            List<String> audit = new ArrayList<>();
            assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), audit)
                            .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf()));
            List<StubSwordServer.Recorded> r = s.requestsExceptServiceDocument();
            assertEquals("DELETE /edit/7", r.get(r.size() - 1).method + " " + r.get(r.size() - 1).path);
            assertTrue(audit.stream().anyMatch(l -> l.startsWith("removed half-made item")));
        }
    }

    @Test
    @DisplayName("ES03 401 shows the spec message and the password appears in no log line or message")
    void es03AuthFailure() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("GET /sd", 401, "");
            List<String> audit = new ArrayList<>();
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), audit)
                            .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf()));
            assertEquals(DepositFailedException.Kind.AUTH, e.getKind());
            assertEquals("Cannot authenticate to repository \u2014 contact administrator", e.getUserMessage());
            for (String line : audit) {
                assertFalse(line.contains(Fixtures.PASSWORD));
            }
            assertFalse(Fixtures.config(s).toString().contains(Fixtures.PASSWORD));
            assertFalse(String.valueOf(e.getCause()).contains(Fixtures.PASSWORD));
        }
    }

    @Test
    @DisplayName("ES03 403 on deposit is treated the same as 401")
    void es03Forbidden() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            s.on("POST /col/papers", 403, "");
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), new ArrayList<>())
                            .deposit("researcher1", Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf()));
            assertEquals(DepositFailedException.Kind.AUTH, e.getKind());
        }
    }

    @Test
    @DisplayName("ES04 a file that is neither PDF nor ZIP is refused, naming the accepted types")
    void es04WrongType() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), new ArrayList<>()).deposit("researcher1",
                            Fixtures.raoPaper(), null, "setup.pdf", new byte[] {'M', 'Z', 0, 0}));
            assertEquals(DepositFailedException.Kind.REJECTED_UPLOAD, e.getKind());
            assertEquals("This file type is not accepted. Accepted types: application/pdf, application/zip", e.getUserMessage());
            assertTrue(s.requestsExceptServiceDocument().isEmpty());
        }
    }

    @Test
    @DisplayName("ES04 a collection that does not accept the file explains what it does accept")
    void es04CollectionRefuses() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), new ArrayList<>()).deposit("researcher1",
                            Fixtures.raoPaper(), s.base() + "/col/images", "paper.pdf", Fixtures.pdf()));
            assertEquals(DepositFailedException.Kind.REJECTED_UPLOAD, e.getKind());
            assertEquals("This collection does not accept this file. It accepts: image/jpeg, "
                    + "packaging http://purl.org/net/sword/package/Binary", e.getUserMessage());
            assertTrue(s.requestsExceptServiceDocument().isEmpty());
        }
    }

    @Test
    @DisplayName("ES04 a file over the size limit is refused before upload")
    void es04TooLarge() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            SwordEndpointConfig small = SwordEndpointConfig.builder().serviceDocumentUrl(s.base() + "/sd")
                    .username("u").password("p").maxUploadBytes(10).build();
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(small, new ArrayList<>()).deposit("researcher1",
                            Fixtures.raoPaper(), null, "paper.pdf", Fixtures.pdf()));
            assertEquals(DepositFailedException.Kind.REJECTED_UPLOAD, e.getKind());
            assertTrue(e.getUserMessage().startsWith("The file is larger than the"));
            assertTrue(s.requests.isEmpty());
        }
    }

    @Test
    @DisplayName("BS03 a collection that is not in the Service Document is refused")
    void unknownCollection() throws Exception {
        try (StubSwordServer s = new StubSwordServer().happy()) {
            DepositFailedException e = assertThrows(DepositFailedException.class, () ->
                    Fixtures.service(Fixtures.config(s), new ArrayList<>()).deposit("researcher1",
                            Fixtures.raoPaper(), "http://evil.example/col", "paper.pdf", Fixtures.pdf()));
            assertTrue(e.getUserMessage().startsWith("That collection is not offered by this repository."));
            assertTrue(s.requestsExceptServiceDocument().isEmpty());
        }
    }

    @Test
    @DisplayName("Unreachable repository gives a retry message, not a stack trace")
    void unreachable() throws Exception {
        String base;
        try (StubSwordServer s = new StubSwordServer()) {
            base = s.base();
        }
        SwordEndpointConfig c = SwordEndpointConfig.builder().serviceDocumentUrl(base + "/sd")
                .username("u").password("p").timeoutSeconds(2).build();
        DepositFailedException e = assertThrows(DepositFailedException.class, () -> Fixtures.service(c, new ArrayList<>()).collections());
        assertEquals(DepositFailedException.Kind.UNAVAILABLE, e.getKind());
        assertNotNull(e.getUserMessage());
    }
}
