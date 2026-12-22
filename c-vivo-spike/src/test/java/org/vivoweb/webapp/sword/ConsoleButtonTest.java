// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.vivoweb.webapp.sword.cli.ConsoleServer;
import org.vivoweb.webapp.sword.cli.SpikeMainAccess;

/**
 * The console's "Send a VIVO paper to DSpace" button (a demo aid, not a spec screen). It runs the
 * same BS03 deposit as the command line; these tests use the in-process stub server.
 */
class ConsoleButtonTest {

    private static final String ITEM_JSON = "{\"uuid\":\"u-77\",\"type\":\"item\",\"metadata\":{"
            + "\"dc.contributor.author\":[{\"value\":\"Rao, Meera (fictional)\",\"place\":0},"
            + "{\"value\":\"Okafor, Daniel (fictional)\",\"place\":1}],"
            + "\"dc.date\":[{\"value\":\"2024-03\",\"place\":0}],"
            + "\"dc.identifier\":[{\"value\":\"https://doi.org/10.99999/fictional.2024.001\",\"place\":0}],"
            + "\"dc.title\":[{\"value\":\"Tidal marsh field notes, 1971-1979: a reading\",\"place\":0}],"
            + "\"dc.type\":[{\"value\":\"Article\",\"place\":0}]}}";

    private Map<String, String> env(StubSwordServer s, Path pdf) {
        Map<String, String> env = new HashMap<>();
        env.put("SWORD_SERVICE_DOCUMENT_URL", s.base() + "/sd");
        env.put("SWORD_USERNAME", "svc@example.invalid");
        env.put("SWORD_PASSWORD", Fixtures.PASSWORD);
        env.put("CONSOLE_DEMO_FILE", pdf.toString());
        env.put("CONSOLE_DEMO_COLLECTION", s.base() + "/col/papers");
        env.put("DSPACE_REST_URL", s.base() + "/api");
        return env;
    }

    private static HttpResponse<String> post(ConsoleServer c, boolean withHeader) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + SpikeMainAccess.port(c) + "/deposit"))
                .POST(HttpRequest.BodyPublishers.noBody());
        if (withHeader) {
            b.header("X-POC-Console", "1");
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @DisplayName("BS03 console button deposits the demo paper and returns what DSpace stored")
    void bs03ConsoleButtonDeposits(@TempDir Path dir) throws Exception {
        Path pdf = Files.write(dir.resolve("rao-tidal-marsh-2024.pdf"), Fixtures.pdf());
        try (StubSwordServer s = new StubSwordServer().happy().on("GET /api/pid/find", 200, ITEM_JSON)) {
            ConsoleServer c = SpikeMainAccess.startConsoleServer(env(s, pdf));
            try {
                HttpResponse<String> r = post(c, true);
                assertEquals(200, r.statusCode());
                String body = r.body();
                assertTrue(body.contains("\"ok\":true"), body);
                assertTrue(body.contains("\"kind\":\"deposited\""), body);
                assertTrue(body.contains("\"item\":\"http://localhost:4000/handle/123456789/77\""), body);
                assertTrue(body.contains("\"handle\":\"123456789/77\""), body);
                assertTrue(body.contains("\"title\":[\"Tidal marsh field notes, 1971-1979: a reading\"]"), body);
                assertTrue(body.contains("\"authors\":[\"Rao, Meera (fictional)\",\"Okafor, Daniel (fictional)\"]"), body);
                assertTrue(body.contains("\"date\":[\"2024-03\"]"), body);
                assertFalse(body.contains(Fixtures.PASSWORD), "password must never reach the page");
                assertEquals(3, s.requestsExceptServiceDocument().stream()
                        .filter(q -> q.method.equals("POST")).count());
            } finally {
                SpikeMainAccess.stop(c);
            }
        }
    }

    @Test
    @DisplayName("ES03 console button shows the spec authentication message and never the password")
    void es03ConsoleButtonAuth(@TempDir Path dir) throws Exception {
        Path pdf = Files.write(dir.resolve("rao-tidal-marsh-2024.pdf"), Fixtures.pdf());
        try (StubSwordServer s = new StubSwordServer().on("GET /sd", 401, "")) {
            ConsoleServer c = SpikeMainAccess.startConsoleServer(env(s, pdf));
            try {
                String body = post(c, true).body();
                assertTrue(body.contains("\"ok\":false"), body);
                assertTrue(body.contains("\"kind\":\"auth\""), body);
                assertTrue(body.contains("Cannot authenticate to repository"), body);
                assertFalse(body.contains(Fixtures.PASSWORD));
            } finally {
                SpikeMainAccess.stop(c);
            }
        }
    }

    @Test
    @DisplayName("Console runner refuses a POST without the console header, so other sites cannot trigger it")
    void consoleHeaderRequired(@TempDir Path dir) throws Exception {
        Path pdf = Files.write(dir.resolve("rao-tidal-marsh-2024.pdf"), Fixtures.pdf());
        try (StubSwordServer s = new StubSwordServer().happy()) {
            ConsoleServer c = SpikeMainAccess.startConsoleServer(env(s, pdf));
            try {
                assertEquals(403, post(c, false).statusCode());
                assertTrue(s.requests.isEmpty(), "no request may reach the repository");
            } finally {
                SpikeMainAccess.stop(c);
            }
        }
    }
}
