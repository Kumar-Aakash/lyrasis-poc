// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

/** What a deposit receipt told us: the IR item URI, the Status IRI and whether it is still in progress. */
public final class SwordDepositResult {
    private final String itemUri;
    private final String editIri;
    private final String statusIri;
    private final boolean inProgress;
    private final int httpStatus;

    public SwordDepositResult(String itemUri, String editIri, String statusIri, boolean inProgress, int httpStatus) {
        this.itemUri = itemUri;
        this.editIri = editIri;
        this.statusIri = statusIri;
        this.inProgress = inProgress;
        this.httpStatus = httpStatus;
    }

    public String getItemUri() { return itemUri; }
    public String getEditIri() { return editIri; }
    public String getStatusIri() { return statusIri; }
    public boolean isInProgress() { return inProgress; }
    public int getHttpStatus() { return httpStatus; }
}
