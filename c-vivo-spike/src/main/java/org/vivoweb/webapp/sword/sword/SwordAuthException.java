// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

/** ES03: the repository answered 401 or 403. */
public class SwordAuthException extends SwordException {
    private static final long serialVersionUID = 1L;
    private final int status;

    public SwordAuthException(int status) {
        super("SWORD server refused the credentials (HTTP " + status + ")");
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}
