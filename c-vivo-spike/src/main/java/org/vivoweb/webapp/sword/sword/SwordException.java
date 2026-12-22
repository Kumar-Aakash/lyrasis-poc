// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

/** Base class for failures talking to a SWORD server. */
public class SwordException extends Exception {
    private static final long serialVersionUID = 1L;

    public SwordException(String message) {
        super(message);
    }

    public SwordException(String message, Throwable cause) {
        super(message, cause);
    }
}
