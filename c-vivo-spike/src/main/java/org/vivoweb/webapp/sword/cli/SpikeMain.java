// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.vivoweb.webapp.sword.model.Publication;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.service.DepositFailedException;
import org.vivoweb.webapp.sword.service.DepositOutcome;
import org.vivoweb.webapp.sword.service.Messages;
import org.vivoweb.webapp.sword.service.PublicationWebpageWriter;
import org.vivoweb.webapp.sword.service.SwordDepositService;
import org.vivoweb.webapp.sword.sword.SwordAdapterFactory;
import org.vivoweb.webapp.sword.sword.SwordCollection;
import org.vivoweb.webapp.sword.sword.SwordProtocolAdapter;

/**
 * Command-line stand-in for the VIVO deposit dialog (Epic 0: "manual Service Document + deposit
 * against a test IR"). Reads the endpoint from environment variables and the publication from flags.
 * Exit codes: 0 ok, 2 usage, 3 disabled, 4 upload rejected, 5 auth, 6 IR error, 7 unreachable.
 */
public final class SpikeMain {

    private SpikeMain() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.getenv(), System.out, System.err));
    }

    static int run(String[] args, Map<String, String> env, PrintStream out, PrintStream err) {
        Messages m = Messages.english();
        if (args.length == 0 || !(args[0].equals("service-document") || args[0].equals("deposit"))) {
            err.println(m.get("sword.cli.usage"));
            return 2;
        }
        SwordEndpointConfig config = SwordEndpointConfig.fromEnvironment(env);
        if (!isLocal(config.getServiceDocumentUrl())) {
            err.println(m.get("sword.cli.not_local", config.getServiceDocumentUrl()));
            return 2;
        }
        SwordProtocolAdapter adapter;
        try {
            adapter = SwordAdapterFactory.forVersion(config, env.getOrDefault("SWORD_CLIENT", "jdk"));
        } catch (IllegalStateException | IllegalArgumentException e) {
            err.println(e.getMessage());
            return 2;
        }
        SwordDepositService service = SwordDepositService.standard(config, adapter);
        out.println(m.get("sword.cli.client", adapter.describe()));
        try {
            if (args[0].equals("service-document")) {
                out.println(m.get("sword.cli.collections", config.getServiceDocumentUrl()));
                for (SwordCollection c : service.collections()) {
                    out.println("  " + c.getTitle() + "\t" + c.getHref());
                    out.println("    accept: " + String.join(", ", c.getAccept()));
                    out.println("    packaging: " + String.join(", ", c.getAcceptPackaging()));
                }
                return 0;
            }
            return deposit(Arrays.copyOfRange(args, 1, args.length), service, out, err, m);
        } catch (DepositFailedException e) {
            err.println(e.getUserMessage());
            switch (e.getKind()) {
                case DISABLED: return 3;
                case REJECTED_UPLOAD: return 4;
                case AUTH: return 5;
                case IR_ERROR: return 6;
                default: return 7;
            }
        }
    }

    private static int deposit(String[] args, SwordDepositService service, PrintStream out, PrintStream err,
                               Messages m) throws DepositFailedException {
        Publication.Builder p = Publication.builder();
        String file = null;
        String collection = null;
        String user = "spike-cli";
        String date = null;
        String precision = null;
        try {
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                String v = i + 1 < args.length ? args[i + 1] : null;
                if (v == null) {
                    throw new IllegalArgumentException(a);
                }
                switch (a) {
                    case "--file": file = v; break;
                    case "--publication-uri": p.uri(v); break;
                    case "--title": p.title(v); break;
                    case "--label": p.label(v); break;
                    case "--author": p.author(v); break;
                    case "--date": date = v; break;
                    case "--date-precision": precision = v; break;
                    case "--doi": p.doi(v); break;
                    case "--abstract": p.abstractText(v); break;
                    case "--type": p.typeUri(v); break;
                    case "--collection": collection = v; break;
                    case "--user": user = v; break;
                    default: throw new IllegalArgumentException(a);
                }
                i++;
            }
            p.dateTime(date).datePrecision(Publication.DatePrecision.parse(precision));
        } catch (IllegalArgumentException e) {
            err.println(m.get("sword.cli.usage"));
            return 2;
        }
        if (file == null) {
            err.println(m.get("sword.cli.usage"));
            return 2;
        }
        byte[] content;
        try {
            content = Files.readAllBytes(Path.of(file));
        } catch (IOException e) {
            err.println(e.getMessage());
            return 2;
        }
        Publication publication = p.build();
        DepositOutcome o = service.deposit(user, publication, collection, Path.of(file).getFileName().toString(), content);
        out.println(o.getMessage());
        out.println("status=" + o.getStatus());
        out.println("collection=" + o.getCollectionHref());
        out.println("item=" + (o.getResult().getItemUri() == null ? "" : o.getResult().getItemUri()));
        out.println("edit_iri=" + (o.getResult().getEditIri() == null ? "" : o.getResult().getEditIri()));
        out.println("status_iri=" + (o.getResult().getStatusIri() == null ? "" : o.getResult().getStatusIri()));
        if (o.getWebsite() != null) {
            PublicationWebpageWriter w = new PublicationWebpageWriter();
            out.println(m.get("sword.cli.website_turtle"));
            out.println(w.toTurtle(o.getWebsite()));
        }
        return 0;
    }

    /** The spike only talks to a repository on this machine (local Docker), never a public server. */
    static boolean isLocal(String url) {
        if (url == null) {
            return false;
        }
        try {
            String host = URI.create(url).getHost();
            List<String> ok = new ArrayList<>(Arrays.asList("localhost", "127.0.0.1", "[::1]", "::1", "dspace"));
            return host != null && ok.contains(host.toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
