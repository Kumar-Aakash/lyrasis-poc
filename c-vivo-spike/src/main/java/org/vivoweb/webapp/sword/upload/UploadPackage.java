// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.upload;

/** One uploaded file, already checked: a PDF or a ZIP treated as a METS package. */
public final class UploadPackage {

    public enum Kind { PDF, METS_ZIP }

    private final String filename;
    private final Kind kind;
    private final byte[] content;
    private final String md5Hex;

    public UploadPackage(String filename, Kind kind, byte[] content, String md5Hex) {
        this.filename = filename;
        this.kind = kind;
        this.content = content;
        this.md5Hex = md5Hex;
    }

    public String getFilename() { return filename; }
    public Kind getKind() { return kind; }
    public byte[] getContent() { return content; }
    public String getMd5Hex() { return md5Hex; }
    public boolean isPdf() { return kind == Kind.PDF; }

    public String getMimeType() {
        return kind == Kind.PDF ? "application/pdf" : "application/zip";
    }
}
