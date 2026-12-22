// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import java.util.ArrayList;
import java.util.List;
import org.vivoweb.webapp.sword.model.Publication;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.sword.DepositPackage;
import org.vivoweb.webapp.sword.sword.SwordAuthException;
import org.vivoweb.webapp.sword.sword.SwordCollection;
import org.vivoweb.webapp.sword.sword.SwordDepositResult;
import org.vivoweb.webapp.sword.sword.SwordException;
import org.vivoweb.webapp.sword.sword.SwordHttpException;
import org.vivoweb.webapp.sword.sword.SwordPackageBuilder;
import org.vivoweb.webapp.sword.sword.SwordProtocolAdapter;
import org.vivoweb.webapp.sword.upload.UploadPackage;
import org.vivoweb.webapp.sword.upload.UploadPackageParser;
import org.vivoweb.webapp.sword.upload.UploadRejectedException;

/**
 * Orchestration for one deposit (TechSpec V1 BS03): check the endpoint is usable, check the
 * file, check the collection accepts it, deposit, log, and return the Website to add.
 */
public final class SwordDepositService {
    private final SwordEndpointConfig config;
    private final SwordProtocolAdapter adapter;
    private final SwordPackageBuilder packageBuilder;
    private final PublicationWebpageWriter webpageWriter;
    private final SwordDepositAuditLog audit;
    private final Messages messages;

    public SwordDepositService(SwordEndpointConfig config, SwordProtocolAdapter adapter,
                               SwordPackageBuilder packageBuilder, PublicationWebpageWriter webpageWriter,
                               SwordDepositAuditLog audit, Messages messages) {
        this.config = config;
        this.adapter = adapter;
        this.packageBuilder = packageBuilder;
        this.webpageWriter = webpageWriter;
        this.audit = audit;
        this.messages = messages;
    }

    public static SwordDepositService standard(SwordEndpointConfig config, SwordProtocolAdapter adapter) {
        return new SwordDepositService(config, adapter, new SwordPackageBuilder(new PublicationDcMapper()),
                new PublicationWebpageWriter(), new SwordDepositAuditLog(), Messages.english());
    }

    /** BS01: fetch and validate the Service Document; the collections become the default choices. */
    public List<SwordCollection> collections() throws DepositFailedException {
        requireUsable();
        try {
            return adapter.listCollections();
        } catch (SwordException e) {
            throw translate(e, null, null, null);
        }
    }

    /** BS03, with ES01 to ES04 as failures. */
    public DepositOutcome deposit(String user, Publication publication, String requestedCollection,
                                  String filename, byte[] content) throws DepositFailedException {
        requireUsable();

        UploadPackage upload;
        try {
            upload = new UploadPackageParser(config.getMaxUploadBytes(), config.getAllowedMimeTypes())
                    .parse(filename, content);
        } catch (UploadRejectedException e) {
            throw rejected(e);
        }

        SwordCollection collection;
        try {
            collection = chooseCollection(requestedCollection);
            checkCollectionAccepts(collection, upload);
        } catch (UploadRejectedException e) {
            throw rejected(e);
        } catch (SwordException e) {
            throw translate(e, user, requestedCollection, publication.getUri());
        }

        DepositPackage pkg = packageBuilder.build(upload, publication);
        SwordDepositResult result;
        try {
            result = adapter.deposit(collection.getHref(), pkg);
        } catch (SwordException e) {
            throw translate(e, user, collection.getHref(), publication.getUri());
        }

        if (result.isInProgress() || result.getItemUri() == null) {
            audit.record(user, config.getId(), collection.getHref(), publication.getUri(), "pending",
                    result.getItemUri(), "status-iri=" + result.getStatusIri());
            return new DepositOutcome(DepositOutcome.Status.PENDING, messages.get("sword.deposit.pending"),
                    result, null, collection.getHref());
        }
        audit.record(user, config.getId(), collection.getHref(), publication.getUri(), "deposited",
                result.getItemUri(), null);
        PublicationWebpageWriter.WebsiteLink website = publication.getUri() == null ? null
                : webpageWriter.websiteFor(publication.getUri(), result.getItemUri(), config.getWebsiteLinkText());
        return new DepositOutcome(DepositOutcome.Status.DEPOSITED,
                messages.get("sword.deposit.success", result.getItemUri()), result, website, collection.getHref());
    }

    private void requireUsable() throws DepositFailedException {
        if (!config.isUsable()) {
            throw new DepositFailedException(DepositFailedException.Kind.DISABLED,
                    messages.get("sword.disabled"), new SwordDisabledException());
        }
    }

    private SwordCollection chooseCollection(String requested) throws SwordException, UploadRejectedException {
        List<SwordCollection> all = adapter.listCollections();
        String href = requested != null && !requested.isBlank() ? requested.trim() : config.getDefaultCollectionHref();
        if (href == null || href.isBlank()) {
            if (all.size() == 1) {
                return all.get(0);
            }
            throw new UploadRejectedException(UploadRejectedException.Reason.NO_COLLECTION, titles(all));
        }
        for (SwordCollection c : all) {
            if (c.getHref().equals(href)) {
                return c;
            }
        }
        throw new UploadRejectedException(UploadRejectedException.Reason.UNKNOWN_COLLECTION, titles(all));
    }

    /** ES04: explain what the collection does accept, from its Service Document entry. */
    private static void checkCollectionAccepts(SwordCollection c, UploadPackage upload) throws UploadRejectedException {
        boolean ok = c.accepts(upload.getMimeType())
                && (upload.isPdf() || c.acceptsPackaging(DepositPackage.PACKAGING_METS));
        if (!ok) {
            List<String> accepted = new ArrayList<>(c.getAccept());
            for (String p : c.getAcceptPackaging()) {
                accepted.add("packaging " + p);
            }
            throw new UploadRejectedException(UploadRejectedException.Reason.COLLECTION_REFUSES_TYPE, accepted);
        }
    }

    private static List<String> titles(List<SwordCollection> all) {
        List<String> out = new ArrayList<>();
        for (SwordCollection c : all) {
            out.add(c.getTitle());
        }
        return out;
    }

    private DepositFailedException rejected(UploadRejectedException e) {
        String max = String.valueOf(config.getMaxUploadBytes() / (1024 * 1024));
        String msg = messages.get(e.getReason().key(), String.join(", ", e.getAccepted()), max);
        return new DepositFailedException(DepositFailedException.Kind.REJECTED_UPLOAD, msg, e);
    }

    private DepositFailedException translate(SwordException e, String user, String collection, String publication) {
        if (e instanceof SwordAuthException) {
            audit.record(user, config.getId(), collection, publication, "auth-failed", null,
                    "http=" + ((SwordAuthException) e).getStatus());
            return new DepositFailedException(DepositFailedException.Kind.AUTH, messages.get("sword.error.auth"), e);
        }
        if (e instanceof SwordHttpException) {
            SwordHttpException h = (SwordHttpException) e;
            audit.record(user, config.getId(), collection, publication, "ir-error", null,
                    "http=" + h.getStatus() + " body=" + h.getBody());
            String summary = h.getSummary() == null ? "" : h.getSummary();
            return new DepositFailedException(DepositFailedException.Kind.IR_ERROR,
                    messages.get("sword.error.ir", String.valueOf(h.getStatus()), summary).trim(), e);
        }
        audit.record(user, config.getId(), collection, publication, "unavailable", null, e.getMessage());
        return new DepositFailedException(DepositFailedException.Kind.UNAVAILABLE, messages.get("sword.error.unavailable"), e);
    }
}
