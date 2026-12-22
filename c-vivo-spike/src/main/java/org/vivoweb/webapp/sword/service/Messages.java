// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.service;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/** User-facing strings live in i18n/swordDeposit*.properties, following VIVO's property-file convention. */
public final class Messages {
    private final ResourceBundle bundle;
    private final Locale locale;

    public Messages(Locale locale) {
        this.locale = locale;
        this.bundle = ResourceBundle.getBundle("i18n.swordDeposit", locale);
    }

    public static Messages english() {
        return new Messages(Locale.ENGLISH);
    }

    public String get(String key, Object... args) {
        String pattern = bundle.getString(key);
        return args.length == 0 ? pattern : new MessageFormat(pattern, locale).format(args);
    }
}
