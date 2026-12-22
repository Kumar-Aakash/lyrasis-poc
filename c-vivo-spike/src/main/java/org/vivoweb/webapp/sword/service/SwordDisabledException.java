// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

/** ES01: deposit is switched off or the endpoint is incomplete. VIVO hides the button and answers 404. */
public class SwordDisabledException extends Exception {
    private static final long serialVersionUID = 1L;

    public SwordDisabledException() {
        super("SWORD deposit is not enabled for this endpoint");
    }
}
