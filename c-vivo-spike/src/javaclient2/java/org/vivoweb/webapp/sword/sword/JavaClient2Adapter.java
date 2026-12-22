// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.abdera.model.Link;
import org.swordapp.client.AuthCredentials;
import org.swordapp.client.Deposit;
import org.swordapp.client.DepositReceipt;
import org.swordapp.client.EntryPart;
import org.swordapp.client.ProtocolViolationException;
import org.swordapp.client.SWORDClient;
import org.swordapp.client.SWORDClientException;
import org.swordapp.client.SWORDCollection;
import org.swordapp.client.SWORDError;
import org.swordapp.client.SWORDWorkspace;
import org.swordapp.client.ServiceDocument;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;

/**
 * The same SWORD 2.0 flow on JavaClient2.0 (org.swordapp:sword2-client 0.9.3), the library
 * TechSpec V1 names. Built only with -Pjavaclient2. Uses the same three-step deposit as the JDK
 * adapter, because DSpace 9.5 refuses the multipart deposit that JavaClient2.0 sends when a
 * Deposit has both an EntryPart and a file. {@link #depositMultipart} keeps the spec's sample
 * shape so the refusal can be shown.
 */
public final class JavaClient2Adapter implements SwordProtocolAdapter {
    private final SwordEndpointConfig config;
    private final SWORDClient client = new SWORDClient();

    public JavaClient2Adapter(SwordEndpointConfig config) {
        this.config = config;
    }

    @Override
    public String describe() {
        return "sword-2.0/javaclient2-0.9.3";
    }

    private AuthCredentials auth() {
        return new AuthCredentials(config.getUsername(), config.getPassword() == null ? "" : config.getPassword());
    }

    @Override
    public List<SwordCollection> listCollections() throws SwordException {
        try {
            ServiceDocument sd = client.getServiceDocument(config.getServiceDocumentUrl(), auth());
            if (sd == null) {
                throw new SwordUnavailableException("No Service Document returned", null);
            }
            List<SwordCollection> out = new ArrayList<>();
            for (SWORDWorkspace w : sd.getWorkspaces()) {
                for (SWORDCollection c : w.getCollections()) {
                    // DSpace lists only multipart accepts; read both lists, as the JDK adapter does.
                    List<String> accept = new ArrayList<>(c.getMultipartAccept());
                    for (String a : c.getSinglepartAccept()) {
                        if (!accept.contains(a)) {
                            accept.add(a);
                        }
                    }
                    out.add(new SwordCollection(c.getHref().toString(), c.getTitle(),
                            accept, c.getAcceptPackaging()));
                }
            }
            return out;
        } catch (SWORDClientException | ProtocolViolationException e) {
            throw translate(e);
        }
    }

    @Override
    public SwordDepositResult deposit(String collectionIri, DepositPackage pkg) throws SwordException {
        try {
            if (!pkg.hasMetadata()) {
                DepositReceipt r = client.deposit(collectionIri, binary(pkg, false), auth());
                return result(r, null);
            }
            Deposit entryOnly = new Deposit();
            entryOnly.setEntryPart(entryPart(pkg.getDublinCore()));
            entryOnly.setInProgress(true);
            DepositReceipt created = client.deposit(collectionIri, entryOnly, auth());
            String editIri = created.getEditLink().getHref();
            String editMedia = created.getEditMediaLink().getHref();
            try {
                client.addToMediaResource(editMedia, binary(pkg, true), auth());
                DepositReceipt done = client.complete(editIri, auth());
                return result(done, editIri);
            } catch (SWORDError | SWORDClientException | ProtocolViolationException e) {
                try {
                    client.delete(editIri, auth());
                } catch (Exception ignored) {
                    // best effort; the original error matters more
                }
                throw e;
            }
        } catch (SWORDError e) {
            throw translate(e);
        } catch (SWORDClientException | ProtocolViolationException e) {
            throw translate(e);
        }
    }

    /** The spec sample's shape: one Deposit with EntryPart and file, sent as RFC 2387 multipart. */
    public SwordDepositResult depositMultipart(String collectionIri, DepositPackage pkg) throws SwordException {
        try {
            Deposit d = binary(pkg, false);
            d.setEntryPart(entryPart(pkg.getDublinCore()));
            return result(client.deposit(collectionIri, d, auth()), null);
        } catch (SWORDError e) {
            throw translate(e);
        } catch (SWORDClientException | ProtocolViolationException e) {
            throw translate(e);
        }
    }

    private static EntryPart entryPart(Map<String, List<String>> dc) {
        EntryPart ep = new EntryPart();
        for (Map.Entry<String, List<String>> e : dc.entrySet()) {
            for (String v : e.getValue()) {
                ep.addDublinCore(e.getKey(), v);
            }
        }
        return ep;
    }

    private static Deposit binary(DepositPackage pkg, boolean toMediaResource) {
        Deposit d = new Deposit();
        d.setFile(new ByteArrayInputStream(pkg.getContent()));
        d.setContentLength(pkg.getContent().length);
        d.setFilename(pkg.getFilename());
        d.setMimeType(pkg.getMimeType());
        d.setMd5(pkg.getMd5Hex());
        d.setPackaging(pkg.getPackaging() == null ? DepositPackage.PACKAGING_BINARY : pkg.getPackaging());
        if (!toMediaResource) {
            d.setInProgress(false);
        }
        return d;
    }

    private static SwordDepositResult result(DepositReceipt r, String editIri) {
        String alternate = null;
        if (r.getEntry() != null) {
            Link l = r.getEntry().getAlternateLink();
            alternate = l == null ? null : l.getHref().toString();
        }
        boolean archived = alternate != null && (alternate.contains("/handle/") || alternate.contains("/items/"));
        String edit = editIri != null ? editIri : (r.getEditLink() == null ? null : r.getEditLink().getHref());
        String statement = null;
        try {
            statement = r.getAtomStatementLink() == null ? null : r.getAtomStatementLink().getHref();
        } catch (SWORDClientException e) {
            statement = null;
        }
        return new SwordDepositResult(archived ? alternate : null, edit, statement, !archived, r.getStatusCode());
    }

    private static SwordException translate(SWORDError e) {
        int s = e.getStatus();
        if (s == 401 || s == 403) {
            return new SwordAuthException(s);
        }
        return new SwordHttpException(s, e.getErrorBody(), e.getSummary());
    }

    private static SwordException translate(Exception e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        // JavaClient2.0 reports some HTTP failures as SWORDClientException with the status in the text.
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\\b(40[13])\\b").matcher(m);
        if (mm.find()) {
            return new SwordAuthException(Integer.parseInt(mm.group(1)));
        }
        return new SwordUnavailableException("JavaClient2.0 failed: " + e.getClass().getSimpleName() + ": " + m, e);
    }
}
