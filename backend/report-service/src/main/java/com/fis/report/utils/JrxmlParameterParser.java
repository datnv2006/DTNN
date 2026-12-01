package com.fis.report.utils;

import com.fis.report.entity.ReportParameter;
import lombok.extern.slf4j.Slf4j;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Trích tham số nhập từ template báo cáo (JasperReports JRXML hoặc BIRT design) — port từ bộ tham khảo.
 * Trả về danh sách {@link ReportParameter} với các mặc định hợp lý; phần cấu hình chi tiết do parameter designer.
 */
@Slf4j
public final class JrxmlParameterParser {

    private static final String TYPE_STRING = "String";

    private JrxmlParameterParser() {
    }

    public static List<ReportParameter> parse(Long reportConfigId, String xml) {
        if (xml == null || xml.isBlank()) {
            return Collections.emptyList();
        }
        DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
        dbFactory.setNamespaceAware(true);
        try {
            // Chặn XXE
            dbFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        } catch (Exception ignore) {
            // feature không hỗ trợ trên parser hiện tại — bỏ qua
        }
        try {
            DocumentBuilder builder = dbFactory.newDocumentBuilder();
            Document doc = builder.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            Element root = doc.getDocumentElement();
            if (root == null) {
                return Collections.emptyList();
            }
            String rootLn = localName(root);
            if ("jasperReport".equals(rootLn)) {
                return parseJasper(reportConfigId, root);
            }
            if ("report".equals(rootLn)) {
                return parseBirt(reportConfigId, root);
            }
            return Collections.emptyList();
        } catch (Exception e) {
            log.error("Parse tham số template thất bại: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    // ---- Jasper JRXML ----------------------------------------------------------------------------
    private static List<ReportParameter> parseJasper(Long reportConfigId, Element root) {
        List<ReportParameter> result = new ArrayList<>();
        for (Element el : childElements(root)) {
            if ("parameter".equals(localName(el)) && jasperIsForPrompting(el)) {
                ReportParameter p = jasperParameter(reportConfigId, el);
                if (p != null) {
                    result.add(p);
                }
            }
        }
        return result;
    }

    /** @return {@code null} nếu tham số không có tên (bỏ qua). */
    private static ReportParameter jasperParameter(Long reportConfigId, Element el) {
        String hiddenName = el.getAttribute("name");
        if (hiddenName == null || hiddenName.isBlank()) {
            return null;
        }
        ReportParameter p = newDefaultParameter(reportConfigId, hiddenName);
        String label = firstChildText(el, "parameterDescription", "description");
        p.setName(label.isEmpty() ? hiddenName : label);
        String javaClass = el.getAttribute("class");
        if (javaClass == null || javaClass.isBlank()) {
            javaClass = "java.lang.String";
        }
        String type = mapJasperClass(javaClass);
        p.setType(type);
        Element defExpr = firstChildElement(el, "defaultValueExpression");
        if (defExpr != null) {
            p.setDefaultValue(simplifyExpr(defExpr.getTextContent().trim()));
        }
        if ("Date".equalsIgnoreCase(type)) {
            applyDatePicker(p);
        }
        return p;
    }

    private static ReportParameter newDefaultParameter(Long reportConfigId, String hiddenName) {
        ReportParameter p = new ReportParameter();
        p.setReportConfigId(reportConfigId);
        p.setHiddenName(hiddenName);
        p.setName(hiddenName);
        p.setType(TYPE_STRING);
        p.setElementType("Textbox");
        p.setStatus(1);
        p.setRequired(1);
        p.setDisable(0);
        p.setHidden(0);
        return p;
    }

    private static void applyDatePicker(ReportParameter p) {
        p.setElementType("DatePicker");
        if (isEmpty(p.getFormat())) {
            p.setFormat("dd/MM/yyyy");
        }
    }

    private static boolean jasperIsForPrompting(Element el) {
        // Jasper 7 đổi tên thuộc tính thành forPrompting; giữ isForPrompting của mẫu cũ.
        String v = el.getAttribute(el.hasAttribute("forPrompting") ? "forPrompting" : "isForPrompting");
        return v == null || v.isBlank() || !"false".equalsIgnoreCase(v.trim());
    }

    private static String mapJasperClass(String className) {
        String c = className.trim();
        if (c.isEmpty() || "java.lang.String".equals(c) || TYPE_STRING.equals(c)) return TYPE_STRING;
        if ("boolean".equals(c) || "java.lang.Boolean".equals(c)) return "Boolean";
        if ("java.lang.Integer".equals(c) || "int".equals(c) || "java.lang.Long".equals(c) || "long".equals(c)
                || "java.lang.Short".equals(c) || "short".equals(c) || "java.lang.Byte".equals(c) || "byte".equals(c)
                || "java.math.BigInteger".equals(c)) return "Long";
        if ("java.lang.Double".equals(c) || "double".equals(c) || "java.lang.Float".equals(c) || "float".equals(c)
                || "java.math.BigDecimal".equals(c)) return "Double";
        if (c.startsWith("java.util.Date") || c.startsWith("java.sql.") || c.startsWith("java.time.")
                || "java.util.Calendar".equals(c) || "java.util.GregorianCalendar".equals(c)) return "Date";
        return TYPE_STRING;
    }

    private static String simplifyExpr(String expr) {
        if (expr.length() >= 2 && expr.startsWith("\"") && expr.endsWith("\"")) {
            return expr.substring(1, expr.length() - 1).replace("\\\"", "\"");
        }
        return expr;
    }

    // ---- BIRT design -----------------------------------------------------------------------------
    private static List<ReportParameter> parseBirt(Long reportConfigId, Element root) {
        List<ReportParameter> result = new ArrayList<>();
        Element params = firstDescendant(root, "parameters");
        if (params == null) {
            return result;
        }
        for (Element sp : childElements(params)) {
            if ("scalar-parameter".equals(localName(sp))) {
                ReportParameter p = birtParameter(reportConfigId, sp);
                if (p != null) {
                    result.add(p);
                }
            }
        }
        return result;
    }

    /** @return {@code null} nếu tham số khai {@code hidden=true} (bỏ qua). */
    private static ReportParameter birtParameter(Long reportConfigId, Element sp) {
        ReportParameter p = newDefaultParameter(reportConfigId, sp.getAttribute("name"));
        boolean isHidden = false;
        for (Element prop : childElements(sp)) {
            isHidden |= applyBirtProperty(p, prop);
        }
        if (isHidden) {
            return null;
        }
        if ("Date".equalsIgnoreCase(p.getType())) {
            applyDatePicker(p);
        }
        return p;
    }

    /** @return {@code true} nếu property này khai tham số bị ẩn. */
    private static boolean applyBirtProperty(ReportParameter p, Element prop) {
        String text = prop.getTextContent().trim();
        switch (prop.getAttribute("name")) {
            case "hidden" -> {
                return "true".equalsIgnoreCase(text);
            }
            case "dataType" -> applyBirtDataType(p, text.toLowerCase());
            case "controlType" -> applyBirtControlType(p, text.toLowerCase());
            case "isRequired" -> applyBirtRequired(p, text);
            case "promptText" -> applyBirtPromptText(p, text);
            default -> { /* property khác không ảnh hưởng tới tham số nhập */ }
        }
        return false;
    }

    private static void applyBirtRequired(ReportParameter p, String text) {
        if ("false".equalsIgnoreCase(text)) {
            p.setRequired(0);
        }
    }

    private static void applyBirtPromptText(ReportParameter p, String text) {
        if (!text.isEmpty()) {
            p.setName(text);
        }
    }

    private static void applyBirtDataType(ReportParameter p, String dataType) {
        switch (dataType) {
            case "boolean" -> p.setType("Boolean");
            case "date", "time" -> p.setType("Date");
            case "decimal", "float" -> p.setType("Double");
            case "integer" -> p.setType("Long");
            default -> { /* giữ kiểu String mặc định */ }
        }
    }

    private static void applyBirtControlType(ReportParameter p, String controlType) {
        switch (controlType) {
            case "list-box" -> p.setElementType("Selectbox");
            case "radio-button" -> p.setElementType("RadioButton");
            case "check-box" -> p.setElementType("Checkbox");
            default -> { /* giữ Textbox mặc định */ }
        }
    }

    // ---- DOM helpers -----------------------------------------------------------------------------
    private static List<Element> childElements(Element parent) {
        List<Element> out = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0, n = nodes.getLength(); i < n; i++) {
            if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                out.add((Element) nodes.item(i));
            }
        }
        return out;
    }

    private static String localName(Element el) {
        String ln = el.getLocalName();
        if (ln != null && !ln.isEmpty()) return ln;
        String nn = el.getNodeName();
        int colon = nn.indexOf(':');
        return colon >= 0 ? nn.substring(colon + 1) : nn;
    }

    private static Element firstChildElement(Element parent, String ln) {
        NodeList nodes = parent.getChildNodes();
        for (int i = 0, n = nodes.getLength(); i < n; i++) {
            Node node = nodes.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && ln.equals(localName((Element) node))) {
                return (Element) node;
            }
        }
        return null;
    }

    private static String firstChildText(Element parent, String... childLns) {
        for (String ln : childLns) {
            Element ch = firstChildElement(parent, ln);
            if (ch != null) {
                String t = ch.getTextContent().trim();
                if (!t.isEmpty()) return t;
            }
        }
        return "";
    }

    private static Element firstDescendant(Element start, String ln) {
        if (ln.equals(localName(start))) return start;
        NodeList children = start.getChildNodes();
        for (int i = 0, n = children.getLength(); i < n; i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element found = firstDescendant((Element) node, ln);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}
