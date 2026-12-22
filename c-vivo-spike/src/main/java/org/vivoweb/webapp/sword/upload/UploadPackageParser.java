// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.upload;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;

/**
 * Classifies an upload as PDF or ZIP from its first bytes, not from the name or the browser's
 * Content-Type, and checks size. It does not open the ZIP: TechSpec V1 says VIVO passes a METS
 * package through unmodified.
 */
public final class UploadPackageParser {
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};

    private final long maxBytes;
    private final List<String> allowedMimeTypes;

    public UploadPackageParser(long maxBytes, List<String> allowedMimeTypes) {
        this.maxBytes = maxBytes;
        this.allowedMimeTypes = allowedMimeTypes;
    }

    public UploadPackage parse(String originalFilename, byte[] content) throws UploadRejectedException {
        if (content == null || content.length == 0) {
            throw new UploadRejectedException(UploadRejectedException.Reason.NO_FILE, allowedMimeTypes);
        }
        if (content.length > maxBytes) {
            throw new UploadRejectedException(UploadRejectedException.Reason.TOO_LARGE, allowedMimeTypes);
        }
        UploadPackage.Kind kind;
        if (startsWith(content, PDF_MAGIC)) {
            kind = UploadPackage.Kind.PDF;
        } else if (startsWith(content, ZIP_MAGIC)) {
            kind = UploadPackage.Kind.METS_ZIP;
        } else {
            throw new UploadRejectedException(UploadRejectedException.Reason.UNSUPPORTED_TYPE, allowedMimeTypes);
        }
        String mime = kind == UploadPackage.Kind.PDF ? "application/pdf" : "application/zip";
        if (!allowedMimeTypes.contains(mime)) {
            throw new UploadRejectedException(UploadRejectedException.Reason.UNSUPPORTED_TYPE, allowedMimeTypes);
        }
        return new UploadPackage(safeFilename(originalFilename, kind), kind, content, md5Hex(content));
    }

    /** Keeps the base name, replaces anything unusual, and makes the extension match the content. */
    public static String safeFilename(String name, UploadPackage.Kind kind) {
        String ext = kind == UploadPackage.Kind.PDF ? ".pdf" : ".zip";
        String base = name == null ? "" : name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("^\\.+", "");
        if (base.toLowerCase(java.util.Locale.ROOT).endsWith(ext)) {
            base = base.substring(0, base.length() - ext.length());
        }
        if (base.isEmpty()) {
            base = "upload";
        }
        if (base.length() > 120) {
            base = base.substring(0, 120);
        }
        return base + ext;
    }

    public static String md5Hex(byte[] content) {
        try {
            byte[] d = MessageDigest.getInstance("MD5").digest(content);
            StringBuilder sb = new StringBuilder(32);
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 is missing from this JVM", e);
        }
    }

    private static boolean startsWith(byte[] content, byte[] magic) {
        return content.length >= magic.length && Arrays.equals(Arrays.copyOf(content, magic.length), magic);
    }
}
