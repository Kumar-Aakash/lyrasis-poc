// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

/** ES02: any other non-success answer. Keeps the full body for the audit log. */
public class SwordHttpException extends SwordException {
    private static final long serialVersionUID = 1L;
    private final int status;
    private final String body;
    private final String summary;

    public SwordHttpException(int status, String body, String summary) {
        super("SWORD server answered HTTP " + status + (summary == null ? "" : ": " + summary));
        this.status = status;
        this.body = body == null ? "" : body;
        this.summary = summary;
    }

    public int getStatus() { return status; }
    public String getBody() { return body; }
    /** The atom:summary of a SWORD error document, when the server sent one. */
    public String getSummary() { return summary; }
}
