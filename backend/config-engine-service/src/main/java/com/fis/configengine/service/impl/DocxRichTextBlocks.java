package com.fis.configengine.service.impl;

import org.jsoup.Jsoup;
import org.jsoup.nodes.TextNode;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import javax.xml.XMLConstants;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.fis.configengine.service.impl.DocxTemplateBlocks.*;

/** Inserts sanitized editor HTML after ordinary placeholders have been filled, so user text
 * containing ${...} is never interpreted as a template instruction. HTML mappings must occupy
 * their own paragraph. Supports paragraphs, emphasis, Quill alignment/lists and editable tables.
 */
final class DocxRichTextBlocks {
    private static final String W_VAL = "w:val";

    private DocxRichTextBlocks() { }

    static byte[] insert(byte[] docx, Map<String, String> blocks) throws Exception {
        if (blocks.isEmpty()) return docx;
        return rewrite(docx, xml -> insertInPart(xml, blocks));
    }

    private static byte[] insertInPart(byte[] xml, Map<String, String> blocks) throws Exception {
        String text = new String(xml, StandardCharsets.UTF_8);
        if (blocks.keySet().stream().noneMatch(text::contains)) return xml;
        Document doc = parse(xml);
        for (Element paragraph : elements(doc, "p")) {
            String value = elements(paragraph, "t").stream().map(Node::getTextContent).reduce("", String::concat);
            blocks.entrySet().stream().filter(block -> value.contains(block.getKey())).findFirst()
                    .ifPresent(block -> replaceParagraph(doc, paragraph, value, block));
        }
        return serialize(doc);
    }

    private static void replaceParagraph(Document doc, Element paragraph, String value, Map.Entry<String, String> block) {
        if (!value.trim().equals(block.getKey())) {
            throw new IllegalArgumentException("HTML template mapping must occupy its own paragraph");
        }
        String sanitized = DocContentServiceImpl.sanitize(block.getValue());
        org.jsoup.nodes.Document html = Jsoup.parseBodyFragment(sanitized == null ? "" : sanitized);
        List<Element> replacements = new ArrayList<>();
        for (org.jsoup.nodes.Node child : html.body().childNodes()) appendBlocks(doc, paragraph, child, replacements, 0, null);
        for (Element replacement : replacements) paragraph.getParentNode().insertBefore(replacement, paragraph);
        // Word table cells must retain at least one paragraph.
        if (replacements.isEmpty()) paragraph.getParentNode().insertBefore(paragraph(doc, paragraph, null), paragraph);
        paragraph.getParentNode().removeChild(paragraph);
    }

    private static void appendBlocks(Document doc, Element donor, org.jsoup.nodes.Node node,
                                     List<Element> result, int depth, String marker) {
        if (node instanceof TextNode text) {
            if (!text.isBlank()) { Element p = paragraph(doc, donor, null);run(doc, p, text.getWholeText(), List.of());result.add(p); }
            return;
        }
        if (!(node instanceof org.jsoup.nodes.Element html)) return;
        String tag = html.normalName();
        if (tag.equals("table")) { result.add(table(doc, donor, html));return; }
        if (isList(tag)) {
            appendList(doc, donor, html, result, depth);
            return;
        }
        if (tag.equals("div") && html.children().stream().anyMatch(org.jsoup.nodes.Element::isBlock)) {
            for (org.jsoup.nodes.Node child : html.childNodes()) appendBlocks(doc, donor, child, result, depth, marker);
            return;
        }
        appendParagraph(doc, donor, html, result, depth, marker);
    }

    private static boolean isList(String tag) { return tag.equals("ul") || tag.equals("ol"); }

    private static void appendList(Document doc, Element donor, org.jsoup.nodes.Element html, List<Element> result, int depth) {
        boolean ordered = html.normalName().equals("ol");
        int index = 1;
        for (org.jsoup.nodes.Element item : html.children()) {
            if (item.normalName().equals("li")) appendBlocks(doc, donor, item, result, depth + 1,
                    ordered && !"bullet".equals(item.attr("data-list")) ? (index++) + ". " : "• ");
        }
    }

    private static void appendParagraph(Document doc, Element donor, org.jsoup.nodes.Element html,
                                        List<Element> result, int depth, String marker) {
        Element p = paragraph(doc, donor, html);
        if (depth > 0) {
            Element indent = element(doc, "ind");indent.setAttributeNS(W, "w:left", Integer.toString(depth * 360));
            child(p, "pPr").appendChild(indent);
        }
        if (marker != null) run(doc, p, marker, List.of());
        List<String> emphasis = html.normalName().matches("h[1-6]") ? List.of("b") : List.of();
        for (org.jsoup.nodes.Node content : html.childNodes()) {
            if (content instanceof org.jsoup.nodes.Element e && isList(e.normalName())) continue;
            inline(doc, p, content, emphasis);
        }
        result.add(p);
        for (org.jsoup.nodes.Element nested : html.children()) {
            if (isList(nested.normalName())) appendBlocks(doc, donor, nested, result, depth, null);
        }
    }

    private static Element table(Document doc, Element donor, org.jsoup.nodes.Element html) {
        Element table = element(doc, "tbl");
        Element props = tableProps(doc, table);
        Map<Integer, Span> spans = new TreeMap<>();
        int columns = 1;
        for (org.jsoup.nodes.Element row : html.select("tr")) {
            // Only rows belonging to this table (nested tables retain their own rows).
            if (row.closest("table") != html) continue;
            Element tr = element(doc, "tr");table.appendChild(tr);
            Map<Integer, Span> nextSpans = new TreeMap<>();
            columns = Math.max(columns, tableRow(doc, donor, tr, row, spans, nextSpans));
            spans = nextSpans;
        }
        Element grid=element(doc,"tblGrid");table.insertBefore(grid,props.getNextSibling());
        for(int i=0;i<columns;i++) {Element col=element(doc,"gridCol");col.setAttributeNS(W,"w:w",Integer.toString(9000/columns));grid.appendChild(col);}
        return table;
    }

    private static Element tableProps(Document doc, Element table) {
        Element props = element(doc, "tblPr");table.appendChild(props);
        Element tableWidth = element(doc, "tblW");tableWidth.setAttributeNS(W, "w:w", "5000");tableWidth.setAttributeNS(W, "w:type", "pct");props.appendChild(tableWidth);
        Element borders = element(doc, "tblBorders");props.appendChild(borders);
        for (String edge : List.of("top", "left", "bottom", "right", "insideH", "insideV")) {
            Element border = element(doc, edge);border.setAttributeNS(W, W_VAL, "single");border.setAttributeNS(W, "w:sz", "4");border.setAttributeNS(W, "w:color", "808080");borders.appendChild(border);
        }
        return props;
    }

    /** Ghi một dòng bảng, trả về số cột của dòng (kể cả ô gộp dọc từ dòng trên). */
    private static int tableRow(Document doc, Element donor, Element tr, org.jsoup.nodes.Element row,
                                Map<Integer, Span> spans, Map<Integer, Span> nextSpans) {
        int column = 0;
        for (org.jsoup.nodes.Element cell : row.children()) {
            if (!List.of("td", "th").contains(cell.normalName())) continue;
            while (spans.containsKey(column)) {
                column = continueSpan(doc, donor, tr, spans.remove(column), column, nextSpans);
            }
            column = tableCell(doc, donor, tr, cell, column, nextSpans);
        }
        while (!spans.isEmpty()) {
            if (spans.keySet().iterator().next() < column) throw new IllegalArgumentException("Overlapping HTML table spans");
            Span span = spans.remove(column);
            if (span == null) {
                Element blank=element(doc,"tc");blank.appendChild(paragraph(doc,donor,null));tr.appendChild(blank);column++;
            } else {
                column = continueSpan(doc, donor, tr, span, column, nextSpans);
            }
        }
        return column;
    }

    private static int continueSpan(Document doc, Element donor, Element tr, Span span, int column, Map<Integer, Span> nextSpans) {
        continuation(doc, donor, tr, span.width());
        if (span.remaining() > 1) nextSpans.put(column,new Span(span.width(),span.remaining()-1));
        return column + span.width();
    }

    private static int tableCell(Document doc, Element donor, Element tr, org.jsoup.nodes.Element cell, int column,
                                 Map<Integer, Span> nextSpans) {
        Element tc = element(doc, "tc");tr.appendChild(tc);
        Element tcPr = element(doc, "tcPr");tc.appendChild(tcPr);
        int width = spanSize(cell.attr("colspan"));
        int height = spanSize(cell.attr("rowspan"));
        if (width > 1) {
            Element span = element(doc, "gridSpan");span.setAttributeNS(W, W_VAL, cell.attr("colspan"));tcPr.appendChild(span);
        }
        if (height > 1) {
            Element merge = element(doc,"vMerge");merge.setAttributeNS(W,W_VAL,"restart");tcPr.appendChild(merge);
            nextSpans.put(column,new Span(width,height-1));
        }
        List<Element> content = cellContent(doc, donor, cell);
        content.forEach(tc::appendChild);
        if (!"p".equals(tc.getLastChild().getLocalName())) tc.appendChild(paragraph(doc, donor, null));
        return column + width;
    }

    private static List<Element> cellContent(Document doc, Element donor, org.jsoup.nodes.Element cell) {
        List<Element> content = new ArrayList<>();
        if (cell.children().stream().anyMatch(org.jsoup.nodes.Element::isBlock)) {
            for (org.jsoup.nodes.Node child : cell.childNodes()) appendBlocks(doc, donor, child, content, 0, null);
        } else {
            Element p = paragraph(doc, donor, cell);
            for (org.jsoup.nodes.Node child : cell.childNodes()) inline(doc, p, child, cell.normalName().equals("th") ? List.of("b") : List.of());
            content.add(p);
        }
        if (content.isEmpty()) content.add(paragraph(doc, donor, null));
        return content;
    }

    private record Span(int width, int remaining) { }
    private static int spanSize(String value) { return value.matches("[1-9]\\d{0,2}") ? Integer.parseInt(value) : 1; }
    private static void continuation(Document doc,Element donor,Element row,int width) {
        Element cell=element(doc,"tc");
        Element props=element(doc,"tcPr");
        row.appendChild(cell);cell.appendChild(props);
        if(width>1) {Element span=element(doc,"gridSpan");span.setAttributeNS(W,W_VAL,Integer.toString(width));props.appendChild(span);}
        props.appendChild(element(doc,"vMerge"));cell.appendChild(paragraph(doc,donor,null));
    }

    private static Element paragraph(Document doc, Element donor, org.jsoup.nodes.Element html) {
        Element p = element(doc, "p");
        Element inherited = child(donor, "pPr");
        Element props = inherited == null ? element(doc, "pPr") : (Element) inherited.cloneNode(true);
        p.appendChild(props);
        if (html != null) {
            for (String alignment : List.of("center", "right", "justify")) {
                if (!html.hasClass("ql-align-" + alignment)) continue;
                Element jc = child(props, "jc");if (jc == null) { jc = element(doc, "jc");props.appendChild(jc); }
                jc.setAttributeNS(W, W_VAL, alignment.equals("justify") ? "both" : alignment);
            }
        }
        return p;
    }

    private static void inline(Document doc, Element p, org.jsoup.nodes.Node node, List<String> flags) {
        if (node instanceof TextNode text) { run(doc, p, text.getWholeText(), flags);return; }
        if (!(node instanceof org.jsoup.nodes.Element html)) return;
        if (html.normalName().equals("br")) { Element r = element(doc, "r");r.appendChild(element(doc, "br"));p.appendChild(r);return; }
        List<String> next = new ArrayList<>(flags);
        String flag = switch (html.normalName()) { case "b", "strong" -> "b"; case "i", "em" -> "i"; case "u" -> "u"; case "s", "strike" -> "strike"; default -> null; };
        if (flag != null && !next.contains(flag)) next.add(flag);
        for (org.jsoup.nodes.Node child : html.childNodes()) inline(doc, p, child, next);
    }

    private static void run(Document doc, Element p, String value, List<String> flags) {
        if (value.isEmpty()) return;
        Element r = element(doc, "r");
        Element props = element(doc, "rPr");
        r.appendChild(props);
        Element font = element(doc, "rFonts");font.setAttributeNS(W, "w:ascii", "Times New Roman");font.setAttributeNS(W, "w:hAnsi", "Times New Roman");props.appendChild(font);
        Element size = element(doc, "sz");size.setAttributeNS(W, W_VAL, "26");props.appendChild(size);
        for (String flag : flags) {
            Element property = element(doc, flag);
            if (flag.equals("u")) {
                property.setAttributeNS(W, W_VAL, "single");
            }
            props.appendChild(property);
        }
        Element text = element(doc, "t");text.setAttributeNS(XMLConstants.XML_NS_URI, "xml:space", "preserve");text.setTextContent(value);r.appendChild(text);p.appendChild(r);
    }

    private static Element element(Document doc, String name) { return doc.createElementNS(W, "w:" + name); }
}
