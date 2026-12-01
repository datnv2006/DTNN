package com.fis.configengine.service.impl;

import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Template-owned conditional blocks: a Word content-control tag is {@code if:VISIBLE_WHEN}.
 * Uses the same expression grammar as form metadata; no document codes are embedded here.
 * Untagged templates and all other package parts are retained verbatim.
 */
final class DocxTemplateBlocks {
    static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final Pattern HEADER_FOOTER_PART = Pattern.compile("word/(header|footer)\\d+\\.xml");

    private DocxTemplateBlocks() { }

    static byte[] select(byte[] template, Map<String, String> context) throws Exception {
        // A template without conditional content controls needs no OOXML rewrite.
        return rewrite(template, xml -> selectInPart(xml, context));
    }

    private static byte[] selectInPart(byte[] xml, Map<String, String> context) throws Exception {
        if (!new String(xml, StandardCharsets.UTF_8).contains("if:")) return xml;
        Document doc = parse(xml);
        List<Element> controls = elements(doc, "sdt");
        // Children before parents, including conditions nested inside a hidden parent.
        for (int i = controls.size() - 1; i >= 0; i--) {
            applyCondition(controls.get(i), context);
        }
        return serialize(doc);
    }

    private static void applyCondition(Element control, Map<String, String> context) {
        Element properties = child(control, "sdtPr");
        Element tag = properties == null ? null : child(properties, "tag");
        String value = tag == null ? "" : tag.getAttributeNS(W, "val");
        if (!value.startsWith("if:")) return;
        Node parent = control.getParentNode();
        if (DocFieldExpressionEvaluator.isVisible(value.substring(3), context)) {
            Element content = child(control, "sdtContent");
            if (content != null) {
                while (content.hasChildNodes()) parent.insertBefore(content.getFirstChild(), control);
            }
        }
        parent.removeChild(control);
    }

    interface XmlEdit { byte[] apply(byte[] xml) throws Exception; }

    static byte[] rewrite(byte[] bytes, XmlEdit edit) throws Exception {
        // Legacy callers/tests can supply non-DOCX bytes; the document generator validates those.
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') return bytes;
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(bytes));
             ZipOutputStream output = new ZipOutputStream(result)) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                byte[] content = input.readAllBytes();
                String name = entry.getName();
                if (name.equals("word/document.xml") || HEADER_FOOTER_PART.matcher(name).matches()) {
                    content = edit.apply(content);
                }
                ZipEntry copy = new ZipEntry(name);
                if (entry.getTime() >= 0) copy.setTime(entry.getTime());
                output.putNextEntry(copy);output.write(content);output.closeEntry();
            }
        }
        return result.toByteArray();
    }

    static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    static byte[] serialize(Document doc) throws Exception {
        TransformerFactory factory = TransformerFactory.newDefaultInstance();
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        factory.newTransformer().transform(new DOMSource(doc), new StreamResult(bytes));
        return bytes.toByteArray();
    }

    static List<Element> elements(Node node, String local) {
        NodeList nodes = node instanceof Document d ? d.getElementsByTagNameNS(W, local)
                : ((Element) node).getElementsByTagNameNS(W, local);
        List<Element> result = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) result.add((Element) nodes.item(i));
        return result;
    }

    static Element child(Element parent, String local) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && W.equals(e.getNamespaceURI()) && local.equals(e.getLocalName())) return e;
        }
        return null;
    }
}
