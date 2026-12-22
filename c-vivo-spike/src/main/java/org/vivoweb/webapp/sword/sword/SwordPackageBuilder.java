// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.vivoweb.webapp.sword.model.Publication;
import org.vivoweb.webapp.sword.service.PublicationDcMapper;
import org.vivoweb.webapp.sword.upload.UploadPackage;

/**
 * Builds the deposit from the upload type (TechSpec V1, "SWORD v2 package construction"):
 * PDF gets Dublin Core from the publication and no packaging URI; a ZIP gets the METS SIP
 * packaging URI and no injected metadata.
 */
public final class SwordPackageBuilder {
    private final PublicationDcMapper mapper;

    public SwordPackageBuilder(PublicationDcMapper mapper) {
        this.mapper = mapper;
    }

    public DepositPackage build(UploadPackage upload, Publication publication) {
        if (upload.isPdf()) {
            Map<String, List<String>> dc = mapper.map(publication);
            // As in the spec's sample: no title means no entry part, so the file goes alone.
            if (!dc.containsKey("title")) {
                dc = Collections.emptyMap();
            }
            return new DepositPackage(upload.getFilename(), "application/pdf", null, upload.getContent(),
                    upload.getMd5Hex(), dc, null);
        }
        return new DepositPackage(upload.getFilename(), "application/zip", DepositPackage.PACKAGING_METS,
                upload.getContent(), upload.getMd5Hex(), Collections.emptyMap(), null);
    }
}
