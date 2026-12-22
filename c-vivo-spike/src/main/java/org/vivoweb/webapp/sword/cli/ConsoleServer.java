// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.cli;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Demo aid for the POC console (not part of TechSpec V1): a small HTTP front for the
 * "Send a VIVO paper to DSpace" button. Each POST /deposit runs the same {@link SpikeMain}
 * deposit as the command line, with one fixed fictional publication, then reads the new item
 * back from the DSpace REST API so the page shows what DSpace stored.
 *
 * <p>JDK only (com.sun.net.httpserver and java.net.http). The browser sends no input, so the
 * button can only ever deposit the demo paper. A POST must carry the header
 * {@code X-POC-Console: 1}; browsers cannot add it cross-site without a CORS preflight, which this
 * server never answers. One deposit runs at a time.
 */
public final class ConsoleServer {

    static final String HEADER = "X-POC-Console";
    private static final Pattern FIELD = Pattern.compile("^(status|collection|item)=(.*)$", Pattern.MULTILINE);
    private static final Pattern HANDLE = Pattern.compile("/handle/(\\d+/\\d+)$");

    private final Map<String, String> env;
    private final HttpServer server;
    private final Object depositLock = new Object();

    ConsoleServer(Map<String, String> env, String bind, int port) throws IOException {
        this.env = env;
        this.server = HttpServer.create(new InetSocketAddress(bind, port), 0);
        server.createContext("/health", ex -> send(ex, 200, "{\"ok\":true}"));
        server.createContext("/deposit", this::handleDeposit);
    }

    public static void main(String[] args) throws IOException {
        Map<String, String> env = System.getenv();
        String forward = env.get("CONSOLE_FORWARD");
        if (forward != null && !forward.isBlank()) {
            int local = Integer.parseInt(env.getOrDefault("CONSOLE_FORWARD_LOCAL_PORT", "8080"));
            new LocalForwarder(local, forward.trim()).start();
            System.out.println("Forwarding 127.0.0.1:" + local + " to " + forward.trim());
        }
        int port = Integer.parseInt(env.getOrDefault("CONSOLE_RUNNER_PORT", "8090"));
        ConsoleServer s = new ConsoleServer(env, env.getOrDefault("CONSOLE_RUNNER_BIND", "0.0.0.0"), port);
        s.start();
        System.out.println("Package C console runner listening on port " + s.port());
    }

    void start() {
        server.start();
    }

    void stop() {
        server.stop(0);
    }

    int port() {
        return server.getAddress().getPort();
    }

    /** The fixed demo publication: the same fictional paper that make verify-c deposits. */
    List<String> demoArgs() {
        List<String> a = new ArrayList<>(Arrays.asList(
                "deposit",
                "--file", env.getOrDefault("CONSOLE_DEMO_FILE", "/samples/rao-tidal-marsh-2024.pdf"),
                "--publication-uri", "http://localhost:8083/vivo/individual/n1001",
                "--title", "Tidal marsh field notes, 1971-1979: a reading",
                "--author", "Rao, Meera (fictional)",
                "--author", "Okafor, Daniel (fictional)",
                "--date", "2024-03-15", "--date-precision", "year-month",
                "--doi", "10.99999/fictional.2024.001",
                "--abstract", "A fictional paper used to test SWORD deposit.",
                "--type", "bibo:AcademicArticle",
                "--user", "console-demo"));
        String collection = env.getOrDefault("CONSOLE_DEMO_COLLECTION",
                "http://localhost:8080/server/swordv2/collection/123456789/2");
        if (!collection.isBlank()) {
            a.add("--collection");
            a.add(collection);
        }
        return a;
    }

    private void handleDeposit(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            ex.getResponseHeaders().add("Allow", "POST");
            send(ex, 405, "{\"ok\":false,\"kind\":\"method\"}");
            return;
        }
        if (!"1".equals(ex.getRequestHeaders().getFirst(HEADER))) {
            send(ex, 403, "{\"ok\":false,\"kind\":\"forbidden\"}");
            return;
        }
        ex.getRequestBody().readAllBytes();
        String json;
        synchronized (depositLock) {
            json = runDeposit();
        }
        send(ex, 200, json);
    }

    /** Runs the CLI deposit in-process and returns the JSON the console page renders. */
    String runDeposit() {
        long t0 = System.nanoTime();
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(outBuf, true, StandardCharsets.UTF_8);
             PrintStream err = new PrintStream(errBuf, true, StandardCharsets.UTF_8)) {
            code = SpikeMain.run(demoArgs().toArray(new String[0]), env, out, err);
        }
        String stdout = outBuf.toString(StandardCharsets.UTF_8);
        String stderr = errBuf.toString(StandardCharsets.UTF_8).trim();
        long ms = (System.nanoTime() - t0) / 1_000_000;

        Json j = new Json();
        j.put("ran_at", Instant.now().toString());
        j.put("ms", ms);
        j.put("exit_code", code);
        j.put("kind", kind(code));
        j.put("output", (stdout + (stderr.isEmpty() ? "" : "\n" + stderr)).trim());
        if (code != 0) {
            j.put("ok", false);
            j.put("message", stderr.isEmpty() ? stdout.trim() : stderr);
            return j.toString();
        }
        String[] lines = stdout.split("\\R");
        j.put("ok", true);
        j.put("client", lines.length > 0 ? lines[0] : "");
        j.put("message", lines.length > 1 ? lines[1] : "");
        Matcher m = FIELD.matcher(stdout);
        String item = "";
        while (m.find()) {
            j.put(m.group(1), m.group(2).trim());
            if (m.group(1).equals("item")) {
                item = m.group(2).trim();
            }
        }
        if (!item.isEmpty()) {
            j.putRaw("stored", readBack(item));
        }
        return j.toString();
    }

    /** Reads the new item from DSpace REST (anonymous read) so the page shows what DSpace stored. */
    String readBack(String itemUrl) {
        Matcher h = HANDLE.matcher(itemUrl);
        Json r = new Json();
        if (!h.find()) {
            r.put("ok", false);
            r.put("error", "no handle in the item URL");
            return r.toString();
        }
        String api = env.getOrDefault("DSPACE_REST_URL", "http://localhost:8080/server/api");
        String url = api + "/pid/find?id=" + URLEncoder.encode(h.group(1), StandardCharsets.UTF_8);
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NORMAL).build();
            HttpResponse<String> res = client.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20)).header("Accept", "application/json").GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() != 200) {
                r.put("ok", false);
                r.put("error", "DSpace answered HTTP " + res.statusCode());
                return r.toString();
            }
            String body = res.body();
            r.put("ok", true);
            r.put("handle", h.group(1));
            r.putList("title", metadata(body, "dc.title"));
            r.putList("authors", metadata(body, "dc.contributor.author"));
            r.putList("date", metadata(body, "dc.date"));
            r.putList("identifier", metadata(body, "dc.identifier"));
            r.putList("type", metadata(body, "dc.type"));
        } catch (IOException | IllegalArgumentException e) {
            r.put("ok", false);
            r.put("error", "DSpace could not be read: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            r.put("ok", false);
            r.put("error", "interrupted");
        }
        return r.toString();
    }

    /**
     * Pulls the "value" strings of one metadata field out of a DSpace REST item. A small reader
     * for that one shape, so the spike keeps no JSON dependency.
     */
    static List<String> metadata(String itemJson, String field) {
        List<String> values = new ArrayList<>();
        int at = itemJson.indexOf("\"" + field + "\"");
        if (at < 0) {
            return values;
        }
        int open = itemJson.indexOf('[', at);
        if (open < 0) {
            return values;
        }
        int depth = 0;
        int end = open;
        boolean inString = false;
        for (int i = open; i < itemJson.length(); i++) {
            char c = itemJson.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '[') {
                depth++;
            } else if (c == ']' && --depth == 0) {
                end = i;
                break;
            }
        }
        Matcher v = Pattern.compile("\"value\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .matcher(itemJson.substring(open, end + 1));
        while (v.find()) {
            values.add(unescape(v.group(1)));
        }
        return values;
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                b.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n': b.append('\n'); break;
                case 't': b.append('\t'); break;
                case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'u':
                    if (i + 4 < s.length()) {
                        b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        i += 4;
                    }
                    break;
                default: b.append(n);
            }
        }
        return b.toString();
    }

    static String kind(int exitCode) {
        switch (exitCode) {
            case 0: return "deposited";
            case 2: return "usage";
            case 3: return "disabled";
            case 4: return "rejected-upload";
            case 5: return "auth";
            case 6: return "ir-error";
            default: return "unreachable";
        }
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] out = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, out.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(out);
        }
        ex.close();
    }

    /** Minimal JSON object writer (strings, numbers, booleans, string lists, nested raw JSON). */
    static final class Json {
        private final StringBuilder b = new StringBuilder("{");

        private void key(String k) {
            if (b.length() > 1) {
                b.append(',');
            }
            b.append(quote(k)).append(':');
        }

        Json put(String k, String v) {
            key(k);
            b.append(v == null ? "null" : quote(v));
            return this;
        }

        Json put(String k, long v) {
            key(k);
            b.append(v);
            return this;
        }

        Json put(String k, boolean v) {
            key(k);
            b.append(v);
            return this;
        }

        Json putList(String k, List<String> vs) {
            key(k);
            b.append('[');
            for (int i = 0; i < vs.size(); i++) {
                b.append(i == 0 ? "" : ",").append(quote(vs.get(i)));
            }
            b.append(']');
            return this;
        }

        Json putRaw(String k, String json) {
            key(k);
            b.append(json);
            return this;
        }

        static String quote(String s) {
            StringBuilder q = new StringBuilder("\"");
            for (char c : s.toCharArray()) {
                switch (c) {
                    case '"': q.append("\\\""); break;
                    case '\\': q.append("\\\\"); break;
                    case '\n': q.append("\\n"); break;
                    case '\r': q.append("\\r"); break;
                    case '\t': q.append("\\t"); break;
                    default:
                        if (c < 0x20 || c == '<' || c == '>' || c == '&') {
                            q.append(String.format("\\u%04x", (int) c));
                        } else {
                            q.append(c);
                        }
                }
            }
            return q.append('"').toString();
        }

        @Override
        public String toString() {
            return b.toString() + "}";
        }
    }
}
