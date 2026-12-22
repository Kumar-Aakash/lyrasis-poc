// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.cli;

import java.io.PrintStream;
import java.util.Map;

/** Lets tests in the parent package reach SpikeMain's package-private methods. */
public final class SpikeMainAccess {
    private SpikeMainAccess() {
    }

    public static int run(String[] args, Map<String, String> env, PrintStream out, PrintStream err) {
        return SpikeMain.run(args, env, out, err);
    }

    public static boolean isLocal(String url) {
        return SpikeMain.isLocal(url);
    }

    /** Starts the console runner on a free local port; the caller stops it. */
    public static ConsoleServer startConsoleServer(Map<String, String> env) throws java.io.IOException {
        ConsoleServer s = new ConsoleServer(env, "127.0.0.1", 0);
        s.start();
        return s;
    }

    public static int port(ConsoleServer s) {
        return s.port();
    }

    public static void stop(ConsoleServer s) {
        s.stop();
    }
}
