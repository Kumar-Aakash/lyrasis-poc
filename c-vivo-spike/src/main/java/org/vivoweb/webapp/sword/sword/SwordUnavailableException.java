// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

/** The server could not be reached or the answer could not be read. */
public class SwordUnavailableException extends SwordException {
    private static final long serialVersionUID = 1L;

    public SwordUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
