// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A tiny in-process SWORD v2 server for the JUnit tests. Records every request it receives. */
final class StubSwordServer implements AutoCloseable {

    static final class Recorded {
        final String method;
        final String path;
        final Map<String, String> headers;
        final byte[] body;

        Recorded(String method, String path, Map<String, String> headers, byte[] body) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.body = body;
        }

        String header(String name) {
            return headers.get(name.toLowerCase());
        }

        String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    static final class Answer {
        final int status;
        final String body;

        Answer(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    private final HttpServer server;
    private final Map<String, Answer> answers = new HashMap<>();
    final List<Recorded> requests = Collections.synchronizedList(new ArrayList<>());

    StubSwordServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            Map<String, String> h = new HashMap<>();
            exchange.getRequestHeaders().forEach((k, v) -> h.put(k.toLowerCase(), String.join(",", v)));
            String key = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), h, body));
            Answer a = answers.getOrDefault(key, new Answer(404, ""));
            byte[] out = a.body.replace("{base}", base()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/atom+xml");
            exchange.sendResponseHeaders(a.status, out.length == 0 ? -1 : out.length);
            if (out.length > 0) {
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(out);
                }
            }
            exchange.close();
        });
        server.start();
    }

    String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    StubSwordServer on(String methodAndPath, int status, String body) {
        answers.put(methodAndPath, new Answer(status, body));
        return this;
    }

    /** A normal DSpace-like server: two collections, entry, media and complete all succeed. */
    StubSwordServer happy() {
        return on("GET /sd", 200, Fixtures.SERVICE_DOCUMENT)
                .on("POST /col/papers", 201, Fixtures.receipt("{base}/edit/7", "{base}/edit-media/7", null))
                .on("POST /edit-media/7", 201, Fixtures.receipt("{base}/edit/7", "{base}/edit-media/7", null))
                .on("POST /edit/7", 200, Fixtures.receipt("{base}/edit/7", "{base}/edit-media/7",
                        "http://localhost:4000/handle/123456789/77"))
                .on("DELETE /edit/7", 204, "");
    }

    List<Recorded> requestsExceptServiceDocument() {
        List<Recorded> out = new ArrayList<>();
        synchronized (requests) {
            for (Recorded r : requests) {
                if (!r.path.equals("/sd")) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
