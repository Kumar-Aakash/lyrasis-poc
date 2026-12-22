// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

/** A deposit that did not happen, with the message the researcher sees (from the locale file). */
public class DepositFailedException extends Exception {
    private static final long serialVersionUID = 1L;

    /** Which error scenario this is, for the caller and the tests. */
    public enum Kind { DISABLED, REJECTED_UPLOAD, AUTH, IR_ERROR, UNAVAILABLE }

    private final Kind kind;
    private final String userMessage;

    public DepositFailedException(Kind kind, String userMessage, Throwable cause) {
        super(userMessage, cause);
        this.kind = kind;
        this.userMessage = userMessage;
    }

    public Kind getKind() { return kind; }
    public String getUserMessage() { return userMessage; }
}
