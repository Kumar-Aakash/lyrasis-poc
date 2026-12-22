// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;

/**
 * SWORD 2.0 client on the JDK's own HTTP client (no third-party libraries).
 *
 * <p>A PDF with Dublin Core is deposited in three requests, because DSpace 9.5 refuses the
 * single multipart request ("RFC2387 Multipart uploads") with HTTP 405 even though its Service
 * Document advertises multipart. Measured on this machine against the local DSpace 9.5 container;
 * see docs/gap-notes/V1-multipart-refused.md.
 * <ol>
 *   <li>POST the Atom entry with Dublin Core to the collection IRI, In-Progress: true.</li>
 *   <li>POST the file to the receipt's edit-media IRI.</li>
 *   <li>POST an empty body to the edit IRI with In-Progress: false to finish the item.</li>
 * </ol>
 * A file with no metadata (or a METS ZIP) goes in one binary POST to the collection IRI.
 * If a later step fails, the half-made item is deleted so the repository is left clean.
 */
public final class SwordV2ClientAdapter implements SwordProtocolAdapter {

    private final SwordEndpointConfig config;
    private final HttpClient http;
    private final Consumer<String> cleanupLog;

    public SwordV2ClientAdapter(SwordEndpointConfig config) {
        this(config, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(config.getTimeoutSeconds(), 15)))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build(), msg -> { });
    }

    public SwordV2ClientAdapter(SwordEndpointConfig config, HttpClient http, Consumer<String> cleanupLog) {
        this.config = config;
        this.http = http;
        this.cleanupLog = cleanupLog;
    }

    @Override
    public String describe() {
        return "sword-2.0/jdk-http";
    }

    @Override
    public List<SwordCollection> listCollections() throws SwordException {
        HttpResponse<String> r = send(base(config.getServiceDocumentUrl()).GET().build());
        return AtomXml.collections(r.body());
    }

    @Override
    public SwordDepositResult deposit(String collectionIri, DepositPackage pkg) throws SwordException {
        if (!pkg.hasMetadata()) {
            HttpResponse<String> r = send(binaryRequest(collectionIri, pkg, false));
            return resultFrom(r);
        }

        HttpRequest.Builder entry = base(collectionIri)
                .header("Content-Type", "application/atom+xml;type=entry")
                .header("In-Progress", "true")
                .POST(HttpRequest.BodyPublishers.ofString(AtomXml.entry(pkg.getDublinCore()), StandardCharsets.UTF_8));
        if (pkg.getSlug() != null) {
            entry.header("Slug", pkg.getSlug());
        }
        HttpResponse<String> created = send(entry.build());
        Map<String, String> links = AtomXml.links(created.body());
        String editIri = links.get(AtomXml.REL_EDIT);
        String editMedia = links.get(AtomXml.REL_EDIT_MEDIA);
        if (editIri == null || editMedia == null) {
            throw new SwordHttpException(created.statusCode(), created.body(),
                    "Deposit receipt has no edit or edit-media link");
        }
        try {
            send(binaryRequest(editMedia, pkg, true));
            HttpResponse<String> done = send(base(editIri)
                    .header("In-Progress", "false")
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build());
            SwordDepositResult r = resultFrom(done);
            return new SwordDepositResult(r.getItemUri(), editIri, r.getStatusIri(), r.isInProgress(), r.getHttpStatus());
        } catch (SwordException e) {
            deleteQuietly(editIri);
            throw e;
        }
    }

    private HttpRequest binaryRequest(String iri, DepositPackage pkg, boolean toMediaResource) {
        HttpRequest.Builder b = base(iri)
                .header("Content-Type", pkg.getMimeType())
                .header("Content-Disposition", "attachment; filename=" + pkg.getFilename())
                .header("Content-MD5", pkg.getMd5Hex())
                .header("Packaging", pkg.getPackaging() == null ? DepositPackage.PACKAGING_BINARY : pkg.getPackaging())
                .POST(HttpRequest.BodyPublishers.ofByteArray(pkg.getContent()));
        if (!toMediaResource) {
            b.header("In-Progress", "false");
            if (pkg.getSlug() != null) {
                b.header("Slug", pkg.getSlug());
            }
        }
        return b.build();
    }

    private SwordDepositResult resultFrom(HttpResponse<String> r) throws SwordException {
        Map<String, String> links = AtomXml.links(r.body());
        String alternate = links.get(AtomXml.REL_ALTERNATE);
        boolean archived = alternate != null && (alternate.contains("/handle/") || alternate.contains("/items/"));
        return new SwordDepositResult(archived ? alternate : null, links.get(AtomXml.REL_EDIT),
                links.get(AtomXml.REL_STATEMENT), !archived, r.statusCode());
    }

    private void deleteQuietly(String editIri) {
        try {
            HttpResponse<String> r = http.send(base(editIri).DELETE().build(), HttpResponse.BodyHandlers.ofString());
            cleanupLog.accept("removed half-made item " + editIri + " (HTTP " + r.statusCode() + ")");
        } catch (IOException e) {
            cleanupLog.accept("could not remove half-made item " + editIri + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private HttpRequest.Builder base(String iri) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(iri))
                .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                .header("Accept", "application/atom+xml, application/atomsvc+xml, application/xml");
        if (config.getUsername() != null) {
            String pw = config.getPassword() == null ? "" : config.getPassword();
            String token = Base64.getEncoder().encodeToString(
                    (config.getUsername() + ":" + pw).getBytes(StandardCharsets.UTF_8));
            b.header("Authorization", "Basic " + token);
        }
        return b;
    }

    private HttpResponse<String> send(HttpRequest request) throws SwordException {
        HttpResponse<String> r;
        try {
            r = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new SwordUnavailableException("Could not reach the SWORD server at "
                    + request.uri().getScheme() + "://" + request.uri().getAuthority(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SwordUnavailableException("Interrupted while waiting for the SWORD server", e);
        }
        int s = r.statusCode();
        if (s == 401 || s == 403) {
            throw new SwordAuthException(s);
        }
        if (s < 200 || s > 299) {
            throw new SwordHttpException(s, r.body(), AtomXml.errorSummary(r.body()));
        }
        return r;
    }
}
