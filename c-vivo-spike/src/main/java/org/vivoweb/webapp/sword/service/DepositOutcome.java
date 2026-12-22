// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import org.vivoweb.webapp.sword.sword.SwordDepositResult;

/** What the researcher is told after a deposit, plus the Website to add when there is an item URI. */
public final class DepositOutcome {

    public enum Status { DEPOSITED, PENDING }

    private final Status status;
    private final String message;
    private final SwordDepositResult result;
    private final PublicationWebpageWriter.WebsiteLink website;
    private final String collectionHref;

    public DepositOutcome(Status status, String message, SwordDepositResult result,
                          PublicationWebpageWriter.WebsiteLink website, String collectionHref) {
        this.status = status;
        this.message = message;
        this.result = result;
        this.website = website;
        this.collectionHref = collectionHref;
    }

    public Status getStatus() { return status; }
    public String getMessage() { return message; }
    public SwordDepositResult getResult() { return result; }
    /** Null while the deposit is pending IR review. */
    public PublicationWebpageWriter.WebsiteLink getWebsite() { return website; }
    public String getCollectionHref() { return collectionHref; }
}
