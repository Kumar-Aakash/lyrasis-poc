// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.lang.reflect.Constructor;
import java.util.Locale;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;

/**
 * Picks the protocol adapter from the endpoint's protocolVersion (TechSpec V1:
 * SwordAdapterFactory.forVersion(config.getProtocolVersion())).
 *
 * <p>For SWORD 2.0 there are two clients. "jdk" (default) is {@link SwordV2ClientAdapter}.
 * "javaclient2" is the JavaClient2.0-based adapter, only on the classpath when the project is
 * built with -Pjavaclient2.
 */
public final class SwordAdapterFactory {
    public static final String JAVACLIENT2_ADAPTER = "org.vivoweb.webapp.sword.sword.JavaClient2Adapter";

    private SwordAdapterFactory() {
    }

    public static SwordProtocolAdapter forVersion(SwordEndpointConfig config) {
        return forVersion(config, "jdk");
    }

    public static SwordProtocolAdapter forVersion(SwordEndpointConfig config, String client) {
        String v = config.getProtocolVersion() == null ? "v2" : config.getProtocolVersion().toLowerCase(Locale.ROOT);
        switch (v) {
            case "v2": case "2": case "2.0": case "auto":
                return v2(config, client);
            case "v3": case "3": case "3.0":
                return new SwordV3ClientAdapter();
            default:
                throw new IllegalArgumentException("Unknown SWORD protocol version: " + config.getProtocolVersion());
        }
    }

    private static SwordProtocolAdapter v2(SwordEndpointConfig config, String client) {
        String c = client == null ? "jdk" : client.toLowerCase(Locale.ROOT);
        if (c.equals("jdk") || c.equals("native")) {
            return new SwordV2ClientAdapter(config);
        }
        if (c.equals("javaclient2")) {
            try {
                Class<?> k = Class.forName(JAVACLIENT2_ADAPTER);
                Constructor<?> ctor = k.getConstructor(SwordEndpointConfig.class);
                return (SwordProtocolAdapter) ctor.newInstance(config);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("The JavaClient2.0 adapter is not built in. Rebuild with: mvn -Pjavaclient2 package", e);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Could not start the JavaClient2.0 adapter", e);
            }
        }
        throw new IllegalArgumentException("Unknown SWORD client: " + client);
    }
}
