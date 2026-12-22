// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One SWORD endpoint record (TechSpec V1, "Tier 2" fields). In VIVO this would be stored in
 * sword-endpoints.json and edited at /admin/sword; the spike builds it from environment variables.
 * The password is never part of toString().
 */
public final class SwordEndpointConfig {

    public static final long DEFAULT_MAX_UPLOAD_BYTES = 52_428_800L;
    public static final List<String> DEFAULT_ALLOWED_MIME_TYPES =
            Collections.unmodifiableList(Arrays.asList("application/pdf", "application/zip"));

    private final String id;
    private final String displayName;
    private final String serviceDocumentUrl;
    private final String username;
    private final String password;
    private final String websiteLinkText;
    private final boolean enabled;
    private final String protocolVersion;
    private final String defaultCollectionHref;
    private final long maxUploadBytes;
    private final List<String> allowedMimeTypes;
    private final int timeoutSeconds;

    private SwordEndpointConfig(Builder b) {
        this.id = b.id == null ? UUID.randomUUID().toString() : b.id;
        this.displayName = b.displayName;
        this.serviceDocumentUrl = b.serviceDocumentUrl;
        this.username = b.username;
        this.password = b.password;
        this.websiteLinkText = b.websiteLinkText;
        this.enabled = b.enabled;
        this.protocolVersion = b.protocolVersion == null ? "v2" : b.protocolVersion;
        this.defaultCollectionHref = b.defaultCollectionHref;
        this.maxUploadBytes = b.maxUploadBytes <= 0 ? DEFAULT_MAX_UPLOAD_BYTES : b.maxUploadBytes;
        this.allowedMimeTypes = b.allowedMimeTypes == null ? DEFAULT_ALLOWED_MIME_TYPES
                : Collections.unmodifiableList(b.allowedMimeTypes);
        this.timeoutSeconds = b.timeoutSeconds <= 0 ? 60 : b.timeoutSeconds;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Reads the spike's environment variables. SWORD_USERNAME and SWORD_PASSWORD fall back to the
     * DSPACE_SERVICE_USER and DSPACE_SERVICE_PASSWORD names used by the repo's .env file.
     */
    public static SwordEndpointConfig fromEnvironment(Map<String, String> env) {
        Builder b = builder()
                .id("local-dspace")
                .displayName(env.getOrDefault("SWORD_ENDPOINT_NAME", "Local DSpace (demo)"))
                .serviceDocumentUrl(env.getOrDefault("SWORD_SERVICE_DOCUMENT_URL",
                        "http://localhost:8080/server/swordv2/servicedocument"))
                .username(firstNonBlank(env.get("SWORD_USERNAME"), env.get("DSPACE_SERVICE_USER")))
                .password(firstNonBlank(env.get("SWORD_PASSWORD"), env.get("DSPACE_SERVICE_PASSWORD")))
                .websiteLinkText(env.getOrDefault("SWORD_WEBSITE_LINK_TEXT", "Campus Repository (demo)"))
                .enabled(!"false".equalsIgnoreCase(env.getOrDefault("SWORD_ENABLED", "true")))
                .protocolVersion(env.getOrDefault("SWORD_PROTOCOL_VERSION", "v2"))
                .defaultCollectionHref(env.get("SWORD_DEFAULT_COLLECTION"));
        String max = env.get("SWORD_MAX_UPLOAD_BYTES");
        if (max != null && !max.isBlank()) {
            b.maxUploadBytes(Long.parseLong(max.trim()));
        }
        return b.build();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return (b != null && !b.isBlank()) ? b : null;
    }

    /** ES01: a disabled endpoint, or one without a URL or user, offers no deposit. */
    public boolean isUsable() {
        return enabled && serviceDocumentUrl != null && !serviceDocumentUrl.isBlank()
                && username != null && !username.isBlank();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public String getServiceDocumentUrl() { return serviceDocumentUrl; }
    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getWebsiteLinkText() { return websiteLinkText; }
    public boolean isEnabled() { return enabled; }
    public String getProtocolVersion() { return protocolVersion; }
    public String getDefaultCollectionHref() { return defaultCollectionHref; }
    public long getMaxUploadBytes() { return maxUploadBytes; }
    public List<String> getAllowedMimeTypes() { return allowedMimeTypes; }
    public int getTimeoutSeconds() { return timeoutSeconds; }

    @Override
    public String toString() {
        return "SwordEndpointConfig{id=" + id + ", displayName=" + displayName
                + ", serviceDocumentUrl=" + serviceDocumentUrl + ", username=" + username
                + ", password=" + (password == null ? "(none)" : "(set)")
                + ", enabled=" + enabled + ", protocolVersion=" + protocolVersion
                + ", defaultCollectionHref=" + defaultCollectionHref + "}";
    }

    public static final class Builder {
        private String id;
        private String displayName;
        private String serviceDocumentUrl;
        private String username;
        private String password;
        private String websiteLinkText;
        private boolean enabled = true;
        private String protocolVersion;
        private String defaultCollectionHref;
        private long maxUploadBytes;
        private List<String> allowedMimeTypes;
        private int timeoutSeconds;

        public Builder id(String v) { this.id = v; return this; }
        public Builder displayName(String v) { this.displayName = v; return this; }
        public Builder serviceDocumentUrl(String v) { this.serviceDocumentUrl = v; return this; }
        public Builder username(String v) { this.username = v; return this; }
        public Builder password(String v) { this.password = v; return this; }
        public Builder websiteLinkText(String v) { this.websiteLinkText = v; return this; }
        public Builder enabled(boolean v) { this.enabled = v; return this; }
        public Builder protocolVersion(String v) { this.protocolVersion = v; return this; }
        public Builder defaultCollectionHref(String v) { this.defaultCollectionHref = v; return this; }
        public Builder maxUploadBytes(long v) { this.maxUploadBytes = v; return this; }
        public Builder allowedMimeTypes(List<String> v) { this.allowedMimeTypes = Objects.requireNonNull(v); return this; }
        public Builder timeoutSeconds(int v) { this.timeoutSeconds = v; return this; }

        public SwordEndpointConfig build() {
            return new SwordEndpointConfig(this);
        }
    }
}
