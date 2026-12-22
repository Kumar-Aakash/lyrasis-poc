// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.upload.UploadPackageParser;

/**
 * Epic 0 probe: tries the spec's multipart sample with JavaClient2.0 against the local repository
 * and prints what happened. It does not use the result for anything else.
 * Usage: java -cp target/c-vivo-spike.jar:target/lib/* ...JavaClient2Probe COLLECTION_IRI PDF_FILE TITLE
 */
public final class JavaClient2Probe {
    private JavaClient2Probe() {
    }

    public static void main(String[] args) throws Exception {
        SwordEndpointConfig c = SwordEndpointConfig.fromEnvironment(System.getenv());
        String host = java.net.URI.create(c.getServiceDocumentUrl()).getHost();
        if (!("localhost".equals(host) || "127.0.0.1".equals(host))) {
            System.err.println("Local repositories only.");
            System.exit(2);
        }
        byte[] pdf = Files.readAllBytes(Path.of(args[1]));
        Map<String, List<String>> dc = Collections.singletonMap("title", Collections.singletonList(args[2]));
        DepositPackage pkg = new DepositPackage("probe.pdf", "application/pdf", null, pdf,
                UploadPackageParser.md5Hex(pdf), dc, null);
        try {
            SwordDepositResult r = new JavaClient2Adapter(c).depositMultipart(args[0], pkg);
            System.out.println("multipart=accepted item=" + r.getItemUri() + " edit=" + r.getEditIri());
        } catch (SwordHttpException e) {
            System.out.println("multipart=refused http=" + e.getStatus() + " summary=" + e.getSummary());
        } catch (SwordException e) {
            System.out.println("multipart=failed " + e.getMessage());
        }
    }
}
