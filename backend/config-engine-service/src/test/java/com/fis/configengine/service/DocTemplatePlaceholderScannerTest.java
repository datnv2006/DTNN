package com.fis.configengine.service;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Quét placeholder {@code ${...}} trong tệp .docx (cau-hinh-chung-tu.md §4.8). Word hay tách một placeholder
 * thành nhiều run nên phải ghép chữ theo đoạn văn trước khi tìm.
 */
class DocTemplatePlaceholderScannerTest {

    private final DocTemplatePlaceholderScanner scanner = new DocTemplatePlaceholderScanner();

    private static byte[] docx(Map<String, String> parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String body(String paragraphs) {
        return "<w:document><w:body>" + paragraphs + "</w:body></w:document>";
    }

    private static String p(String... runs) {
        StringBuilder sb = new StringBuilder("<w:p><w:pPr><w:jc w:val=\"left\"/></w:pPr>");
        for (String run : runs) {
            sb.append("<w:r><w:t xml:space=\"preserve\">").append(run).append("</w:t></w:r>");
        }
        return sb.append("</w:p>").toString();
    }

    @Test
    void findsPlaceholdersInOrderWithoutDuplicates() throws IOException {
        byte[] file = docx(Map.of("word/document.xml",
                body(p("Số: ${SO_CHUNG_TU}") + p("Ngày ${NGAY_LAP}, hợp đồng ${HOP_DONG}, lại ${SO_CHUNG_TU}"))));

        assertThat(scanner.scan(file)).containsExactly("${SO_CHUNG_TU}", "${NGAY_LAP}", "${HOP_DONG}");
    }

    @Test
    void joinsAPlaceholderThatWordSplitIntoSeveralRuns() throws IOException {
        byte[] file = docx(Map.of("word/document.xml", body(p("Người ký: $", "{NGUOI", "_KY}"))));

        assertThat(scanner.scan(file)).containsExactly("${NGUOI_KY}");
    }

    @Test
    void readsHeadersFootersAndTableCellsToo() throws IOException {
        Map<String, String> parts = new LinkedHashMap<>();
        parts.put("word/document.xml", body("<w:tbl><w:tr><w:tc>" + p("${GOODS_ID}") + "</w:tc></w:tr></w:tbl>"));
        parts.put("word/header1.xml", "<w:hdr>" + p("${DON_VI}") + "</w:hdr>");
        parts.put("word/footer1.xml", "<w:ftr>" + p("Trang ${TRANG}") + "</w:ftr>");

        assertThat(scanner.scan(docx(parts))).containsExactlyInAnyOrder("${GOODS_ID}", "${DON_VI}", "${TRANG}");
    }

    @Test
    void unescapesXmlEntitiesAndTrimsNames() throws IOException {
        byte[] file = docx(Map.of("word/document.xml", body(p("${ TEN &amp; MA }"))));

        assertThat(scanner.scan(file)).containsExactly("${TEN & MA}");
    }

    @Test
    void ignoresEmptyOrUnclosedPlaceholders() throws IOException {
        byte[] file = docx(Map.of("word/document.xml", body(p("${} ${CHUA_DONG") + p("$ {SAI}"))));

        assertThat(scanner.scan(file)).isEmpty();
    }

    @Test
    void notADocx_isRejected() throws IOException {
        var invalidInput1 = "khong phai docx".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> scanner.scan(invalidInput1))
                .isInstanceOf(IllegalArgumentException.class);
        var invalidInput2 = docx(Map.of("word/styles.xml", "<w:styles/>"));
        assertThatThrownBy(() -> scanner.scan(invalidInput2))
                .isInstanceOf(IllegalArgumentException.class);
        var invalidInput3 = new byte[0];
        assertThatThrownBy(() -> scanner.scan(invalidInput3)).isInstanceOf(IllegalArgumentException.class);
    }
}
