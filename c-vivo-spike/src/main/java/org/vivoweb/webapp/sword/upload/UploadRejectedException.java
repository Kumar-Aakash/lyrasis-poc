// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.upload;

import java.util.Collections;
import java.util.List;

/** ES04: the upload is not something this endpoint or collection accepts. */
public class UploadRejectedException extends Exception {
    private static final long serialVersionUID = 1L;

    /** Message keys, kept in i18n/swordDeposit.properties. */
    public enum Reason {
        NO_FILE("sword.upload.no_file"),
        TOO_LARGE("sword.upload.too_large"),
        UNSUPPORTED_TYPE("sword.upload.unsupported_type"),
        COLLECTION_REFUSES_TYPE("sword.upload.collection_refuses_type"),
        UNKNOWN_COLLECTION("sword.upload.unknown_collection"),
        NO_COLLECTION("sword.upload.no_collection");

        private final String key;

        Reason(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private final Reason reason;
    private final List<String> accepted;

    public UploadRejectedException(Reason reason, List<String> accepted) {
        super(reason.name());
        this.reason = reason;
        this.accepted = accepted == null ? Collections.emptyList() : accepted;
    }

    public Reason getReason() { return reason; }
    /** The types the endpoint or collection does accept, to explain the refusal. */
    public List<String> getAccepted() { return accepted; }
}
