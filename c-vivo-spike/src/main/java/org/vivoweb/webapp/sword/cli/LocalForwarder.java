// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.cli;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Docker helper for the console runner. DSpace writes its own links as localhost:8080, so the
 * client must reach DSpace at that address, as it does on the host. Inside the c-runner
 * container this forwards 127.0.0.1:8080 to the dspace container (CONSOLE_FORWARD=dspace:8080).
 * Plain TCP, loopback only, JDK only. Not used when CONSOLE_FORWARD is unset.
 */
final class LocalForwarder {

    private final ServerSocket listener;
    private final String targetHost;
    private final int targetPort;

    LocalForwarder(int localPort, String target) throws IOException {
        int colon = target.lastIndexOf(':');
        if (colon < 1) {
            throw new IllegalArgumentException("CONSOLE_FORWARD must be host:port");
        }
        this.targetHost = target.substring(0, colon);
        this.targetPort = Integer.parseInt(target.substring(colon + 1));
        this.listener = new ServerSocket();
        listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), localPort));
    }

    void start() {
        Thread t = new Thread(this::acceptLoop, "local-forwarder");
        t.setDaemon(true);
        t.start();
    }

    private void acceptLoop() {
        while (!listener.isClosed()) {
            try {
                Socket client = listener.accept();
                Socket upstream;
                try {
                    upstream = new Socket(targetHost, targetPort);
                } catch (IOException e) {
                    client.close();
                    continue;
                }
                pipe(client, upstream);
                pipe(upstream, client);
            } catch (IOException e) {
                if (listener.isClosed()) {
                    return;
                }
            }
        }
    }

    private static void pipe(Socket from, Socket to) {
        Thread t = new Thread(() -> {
            byte[] buf = new byte[16384];
            try (InputStream in = from.getInputStream(); OutputStream out = to.getOutputStream()) {
                int n;
                while ((n = in.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (IOException e) {
                // the other side closed; fall through and close both
            } finally {
                closeQuietly(from);
                closeQuietly(to);
            }
        }, "local-forwarder-pipe");
        t.setDaemon(true);
        t.start();
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException e) {
            // nothing to do
        }
    }
}
