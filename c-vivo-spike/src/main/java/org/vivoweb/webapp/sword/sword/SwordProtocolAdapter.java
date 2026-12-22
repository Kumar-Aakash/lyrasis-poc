// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.util.List;

/**
 * The seam between VIVO and a SWORD protocol version (TechSpec V1, "SWORD v2 protocol surface").
 * SWORD 2.0 is the only version implemented; a 3.0 adapter can be added behind the same interface.
 */
public interface SwordProtocolAdapter {

    /** GET the Service Document and list its collections (BS01). */
    List<SwordCollection> listCollections() throws SwordException;

    /** Deposit one package into the collection and return what the receipt says (BS03). */
    SwordDepositResult deposit(String collectionIri, DepositPackage pkg) throws SwordException;

    /** A short name for logs, for example "sword-2.0/jdk-http". */
    String describe();
}
