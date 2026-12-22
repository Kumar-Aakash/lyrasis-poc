// SPDX-License-Identifier: BSD-3-Clause
package org.vivoweb.webapp.sword.sword;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Reads and writes the small amount of Atom and SWORD XML the spike needs, with JAXP only.
 * Parsing refuses DOCTYPE declarations so a hostile server cannot use XML external entities.
 */
public final class AtomXml {
    public static final String ATOM = "http://www.w3.org/2005/Atom";
    public static final String APP = "http://www.w3.org/2007/app";
    public static final String SWORD = "http://purl.org/net/sword/terms/";
    public static final String DCTERMS = "http://purl.org/dc/terms/";
    public static final String REL_STATEMENT = "http://purl.org/net/sword/terms/statement";
    public static final String REL_EDIT_MEDIA = "edit-media";
    public static final String REL_EDIT = "edit";
    public static final String REL_ALTERNATE = "alternate";

    private AtomXml() {
    }

    public static Document parse(String xml) throws SwordException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            DocumentBuilder b = f.newDocumentBuilder();
            b.setErrorHandler(null);
            return b.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new SwordUnavailableException("Could not read the XML the SWORD server sent", e);
        }
    }

    /** Lists the app:collection elements of a Service Document. */
    public static List<SwordCollection> collections(String serviceDocumentXml) throws SwordException {
        Document doc = parse(serviceDocumentXml);
        NodeList nodes = doc.getElementsByTagNameNS(APP, "collection");
        List<SwordCollection> out = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element c = (Element) nodes.item(i);
            String href = c.getAttribute("href");
            String title = childText(c, ATOM, "title");
            // Both plain and alternate="multipart-related" accepts count. DSpace 9.5 lists only the
            // multipart one but refuses multipart deposits (see docs/gap-notes/V1-multipart-refused.md).
            List<String> accept = new ArrayList<>();
            for (Element a : children(c, APP, "accept")) {
                String v = a.getTextContent().trim();
                if (!v.isEmpty() && !accept.contains(v)) {
                    accept.add(v);
                }
            }
            List<String> packaging = new ArrayList<>();
            for (Element p : children(c, SWORD, "acceptPackaging")) {
                String v = p.getTextContent().trim();
                if (!v.isEmpty()) {
                    packaging.add(v);
                }
            }
            out.add(new SwordCollection(href, title == null ? href : title, accept, packaging));
        }
        return out;
    }

    /** Maps link rel values to href for the atom:link elements directly under the root entry. */
    public static Map<String, String> links(String entryXml) throws SwordException {
        Document doc = parse(entryXml);
        Map<String, String> out = new LinkedHashMap<>();
        for (Element l : children(doc.getDocumentElement(), ATOM, "link")) {
            String rel = l.getAttribute("rel");
            String href = l.getAttribute("href");
            if (!rel.isEmpty() && !href.isEmpty()) {
                out.putIfAbsent(rel, href);
            }
        }
        return out;
    }

    /** Returns atom:summary from a sword:error document, or null when the body is not one. */
    public static String errorSummary(String body) {
        if (body == null || !body.contains("error")) {
            return null;
        }
        try {
            Document doc = parse(body);
            Element root = doc.getDocumentElement();
            if (!"error".equals(root.getLocalName()) || !SWORD.equals(root.getNamespaceURI())) {
                return null;
            }
            String s = childText(root, ATOM, "summary");
            return s == null ? null : s.trim();
        } catch (SwordException e) {
            return null;
        }
    }

    /** Builds the Atom entry carrying Dublin Core terms (the role EntryPart plays in JavaClient2.0). */
    public static String entry(Map<String, List<String>> dublinCore) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<entry xmlns=\"").append(ATOM).append("\" xmlns:dcterms=\"").append(DCTERMS).append("\">\n");
        List<String> titles = dublinCore.get("title");
        String title = titles == null || titles.isEmpty() ? "Untitled deposit" : titles.get(0);
        sb.append("  <title>").append(escape(title)).append("</title>\n");
        sb.append("  <id>urn:uuid:").append(UUID.randomUUID()).append("</id>\n");
        sb.append("  <updated>").append(Instant.now()).append("</updated>\n");
        sb.append("  <author><name>VIVO SWORD deposit spike</name></author>\n");
        for (Map.Entry<String, List<String>> e : dublinCore.entrySet()) {
            for (String v : e.getValue()) {
                sb.append("  <dcterms:").append(e.getKey()).append('>')
                  .append(escape(v))
                  .append("</dcterms:").append(e.getKey()).append(">\n");
            }
        }
        sb.append("</entry>\n");
        return sb.toString();
    }

    public static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&apos;"); break;
                default:
                    if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') {
                        break; // characters XML 1.0 cannot carry
                    }
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    private static List<Element> children(Element parent, String ns, String local) {
        List<Element> out = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && local.equals(n.getLocalName()) && ns.equals(n.getNamespaceURI())) {
                out.add((Element) n);
            }
        }
        return out;
    }

    private static String childText(Element parent, String ns, String local) {
        List<Element> c = children(parent, ns, local);
        return c.isEmpty() ? null : c.get(0).getTextContent().trim();
    }
}
