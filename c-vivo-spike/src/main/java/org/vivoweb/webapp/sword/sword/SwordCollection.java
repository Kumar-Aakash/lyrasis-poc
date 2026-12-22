// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** A collection listed in a SWORD v2 Service Document. */
public final class SwordCollection {
    private final String href;
    private final String title;
    private final List<String> accept;
    private final List<String> acceptPackaging;

    public SwordCollection(String href, String title, List<String> accept, List<String> acceptPackaging) {
        this.href = href;
        this.title = title;
        this.accept = Collections.unmodifiableList(new ArrayList<>(accept));
        this.acceptPackaging = Collections.unmodifiableList(new ArrayList<>(acceptPackaging));
    }

    public String getHref() { return href; }
    public String getTitle() { return title; }
    public List<String> getAccept() { return accept; }
    public List<String> getAcceptPackaging() { return acceptPackaging; }

    /** True when the collection's sword:accept list covers the MIME type (or is a wildcard). */
    public boolean accepts(String mimeType) {
        String m = mimeType.toLowerCase(Locale.ROOT);
        for (String a : accept) {
            String v = a.trim().toLowerCase(Locale.ROOT);
            if (v.equals("*/*") || v.equals(m)) {
                return true;
            }
            if (v.endsWith("/*") && m.startsWith(v.substring(0, v.length() - 1))) {
                return true;
            }
        }
        return false;
    }

    public boolean acceptsPackaging(String packagingUri) {
        return acceptPackaging.contains(packagingUri);
    }

    @Override
    public String toString() {
        return title + " <" + href + ">";
    }
}
