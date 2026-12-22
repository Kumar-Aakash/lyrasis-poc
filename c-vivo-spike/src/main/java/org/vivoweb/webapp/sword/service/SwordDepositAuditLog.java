// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One log line per deposit attempt: timestamp, depositing user, target collection, status and
 * IR item URI (TechSpec V1 BS03), plus the full IR response body on failure (ES02).
 * It is never given the password, so it cannot log it (ES03).
 */
public final class SwordDepositAuditLog {
    private static final Logger LOG = Logger.getLogger("org.vivoweb.webapp.sword.audit");

    private final Consumer<String> sink;

    public SwordDepositAuditLog() {
        this(line -> LOG.log(Level.INFO, line));
    }

    public SwordDepositAuditLog(Consumer<String> sink) {
        this.sink = sink;
    }

    public void record(String user, String endpointId, String collection, String publicationUri,
                       String status, String itemUri, String detail) {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("timestamp", Instant.now().toString());
        f.put("user", user);
        f.put("endpoint", endpointId);
        f.put("collection", collection);
        f.put("publication", publicationUri);
        f.put("status", status);
        f.put("item", itemUri);
        if (detail != null) {
            f.put("detail", detail);
        }
        StringBuilder sb = new StringBuilder("[sword-deposit]");
        for (Map.Entry<String, String> e : f.entrySet()) {
            sb.append(' ').append(e.getKey()).append('=').append(quote(e.getValue()));
        }
        sink.accept(sb.toString());
    }

    private static String quote(String v) {
        if (v == null) {
            return "-";
        }
        return '"' + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "") + '"';
    }
}
