// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.vivoweb.webapp.sword.model.Publication;
import org.vivoweb.webapp.sword.model.SwordEndpointConfig;
import org.vivoweb.webapp.sword.service.Messages;
import org.vivoweb.webapp.sword.service.PublicationDcMapper;
import org.vivoweb.webapp.sword.service.PublicationWebpageWriter;
import org.vivoweb.webapp.sword.service.SwordDepositAuditLog;
import org.vivoweb.webapp.sword.service.SwordDepositService;
import org.vivoweb.webapp.sword.sword.SwordPackageBuilder;
import org.vivoweb.webapp.sword.sword.SwordV2ClientAdapter;

/** Shared fictional test data. */
final class Fixtures {
    static final String PASSWORD = "not-a-real-password-123";

    static final String SERVICE_DOCUMENT =
            "<?xml version=\"1.0\"?>"
            + "<service xmlns=\"http://www.w3.org/2007/app\" xmlns:atom=\"http://www.w3.org/2005/Atom\""
            + " xmlns:sword=\"http://purl.org/net/sword/terms/\">"
            + "<sword:version>2.0</sword:version><workspace><atom:title>Fictional University</atom:title>"
            + "<collection href=\"{base}/col/papers\"><atom:title>Faculty papers</atom:title>"
            + "<accept>*/*</accept><accept alternate=\"multipart-related\">*/*</accept>"
            + "<sword:acceptPackaging>http://purl.org/net/sword/package/METSDSpaceSIP</sword:acceptPackaging>"
            + "<sword:acceptPackaging>http://purl.org/net/sword/package/Binary</sword:acceptPackaging></collection>"
            + "<collection href=\"{base}/col/images\"><atom:title>Images only</atom:title>"
            + "<accept>image/jpeg</accept>"
            + "<sword:acceptPackaging>http://purl.org/net/sword/package/Binary</sword:acceptPackaging></collection>"
            + "</workspace></service>";

    static final String SWORD_ERROR =
            "<?xml version=\"1.0\"?><sword:error xmlns=\"http://www.w3.org/2005/Atom\""
            + " xmlns:sword=\"http://purl.org/net/sword/terms/\" href=\"http://purl.org/net/sword/error/ErrorContent\">"
            + "<title>ERROR</title><summary>Package could not be unpacked</summary>"
            + "<sword:verboseDescription>stack trace line 1\nline 2</sword:verboseDescription></sword:error>";

    static String receipt(String edit, String editMedia, String alternate) {
        return "<?xml version=\"1.0\"?><entry xmlns=\"http://www.w3.org/2005/Atom\">"
                + "<link rel=\"edit\" href=\"" + edit + "\"/>"
                + "<link rel=\"edit-media\" href=\"" + editMedia + "\"/>"
                + "<link rel=\"http://purl.org/net/sword/terms/statement\" href=\"" + edit + "/statement.atom\"/>"
                + (alternate == null ? "" : "<link rel=\"alternate\" href=\"" + alternate + "\"/>")
                + "</entry>";
    }

    static SwordEndpointConfig config(StubSwordServer s) {
        return SwordEndpointConfig.builder()
                .id("test-ir")
                .displayName("Test IR")
                .serviceDocumentUrl(s.base() + "/sd")
                .username("depositor@fictional.example")
                .password(PASSWORD)
                .websiteLinkText("Campus Repository")
                .defaultCollectionHref(s.base() + "/col/papers")
                .timeoutSeconds(5)
                .build();
    }

    static final List<String> AUDIT = new ArrayList<>();

    static SwordDepositService service(SwordEndpointConfig c, List<String> audit) {
        return new SwordDepositService(c, new SwordV2ClientAdapter(c,
                java.net.http.HttpClient.newHttpClient(), audit::add),
                new SwordPackageBuilder(new PublicationDcMapper()), new PublicationWebpageWriter(),
                new SwordDepositAuditLog(audit::add), Messages.english());
    }

    static Publication raoPaper() {
        return Publication.builder()
                .uri("http://localhost:8083/vivo/individual/n1001")
                .title("Tidal marsh field notes, 1971-1979: a reading")
                .author("Rao, Meera (fictional)")
                .author("Okafor, Daniel (fictional)")
                .dateTime("2024-03-15T00:00:00")
                .datePrecision(Publication.DatePrecision.YEAR_MONTH)
                .doi("10.99999/fictional.2024.001")
                .abstractText("A fictional paper used to test SWORD deposit.")
                .typeUri("http://purl.org/ontology/bibo/AcademicArticle")
                .build();
    }

    static byte[] pdf() {
        return "%PDF-1.4\n% fictional test file\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    }

    static byte[] zip() {
        return new byte[] {'P', 'K', 3, 4, 20, 0, 0, 0, 0, 0};
    }

    private Fixtures() {
    }
}
