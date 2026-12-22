// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.util.List;

/** Placeholder for SWORD 3.0 (TechSpec V1, "SWORD v3 forward compatibility"). Not implemented in v0.1. */
public final class SwordV3ClientAdapter implements SwordProtocolAdapter {

    @Override
    public List<SwordCollection> listCollections() {
        throw new UnsupportedOperationException("SWORD 3.0 is not implemented in this version");
    }

    @Override
    public SwordDepositResult deposit(String collectionIri, DepositPackage pkg) {
        throw new UnsupportedOperationException("SWORD 3.0 is not implemented in this version");
    }

    @Override
    public String describe() {
        return "sword-3.0/not-implemented";
    }
}
