// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything one SWORD deposit sends: the file, its MIME type and packaging, its MD5, and the
 * Dublin Core terms for the Atom entry (empty for METS ZIP deposits).
 */
public final class DepositPackage {
    /** SWORD v2 packaging for a plain file. */
    public static final String PACKAGING_BINARY = "http://purl.org/net/sword/package/Binary";
    /** DSpace METS SIP profile, as named in TechSpec V1. */
    public static final String PACKAGING_METS = "http://purl.org/net/sword/package/METSDSpaceSIP";

    private final String filename;
    private final String mimeType;
    private final String packaging;
    private final byte[] content;
    private final String md5Hex;
    private final Map<String, List<String>> dublinCore;
    private final String slug;

    public DepositPackage(String filename, String mimeType, String packaging, byte[] content, String md5Hex,
                          Map<String, List<String>> dublinCore, String slug) {
        this.filename = filename;
        this.mimeType = mimeType;
        this.packaging = packaging;
        this.content = content;
        this.md5Hex = md5Hex;
        this.dublinCore = Collections.unmodifiableMap(new LinkedHashMap<>(dublinCore));
        this.slug = slug;
    }

    public String getFilename() { return filename; }
    public String getMimeType() { return mimeType; }
    public String getPackaging() { return packaging; }
    public byte[] getContent() { return content; }
    public String getMd5Hex() { return md5Hex; }
    public Map<String, List<String>> getDublinCore() { return dublinCore; }
    public String getSlug() { return slug; }

    /** True when an Atom entry with Dublin Core goes first (PDF deposits with metadata). */
    public boolean hasMetadata() {
        return !dublinCore.isEmpty();
    }
}
