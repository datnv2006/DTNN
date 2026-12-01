package com.fis.file.document;

import static org.assertj.core.api.Assertions.assertThat;

import com.fis.file.document.model.DocxFillData;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.docx4j.TextUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DocxTemplateFillerGridTest {

    private static final ObjectFactory WML = new ObjectFactory();
    private final DocxTemplateFiller filler = new DocxTemplateFiller();

    @Test
    @DisplayName("Mẫu có 2 bảng của 2 lưới: mỗi bảng nhân dòng theo đúng lưới của nó")
    void twoGrids_eachTableRepeatsItsOwnGrid() throws Exception {
        byte[] template = template(
                table(row("STT", "Tên hàng"), row("${GOODS_ROW_NO}", "${GOODS_NAME}")),
                table(row("TT", "Nội dung"), row("${CRITERIA_ROW_NO}", "${CRITERIA_CONTENT}")));
        DocxFillData data = DocxFillData.create()
                .declareGrid("GOODS", List.of("${GOODS_ROW_NO}", "${GOODS_NAME}"))
                .addGridRow("GOODS", Map.of("${GOODS_ROW_NO}", "1", "${GOODS_NAME}", "Nhà bạt"))
                .addGridRow("GOODS", Map.of("${GOODS_ROW_NO}", "2", "${GOODS_NAME}", "Xuồng"))
                .declareGrid("CRITERIA", List.of("${CRITERIA_ROW_NO}", "${CRITERIA_CONTENT}"))
                .addGridRow("CRITERIA", Map.of("${CRITERIA_ROW_NO}", "1", "${CRITERIA_CONTENT}", "Đồng bộ"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("STTTên hàng", "1Nhà bạt", "2Xuồng");
        assertThat(tables.get(1)).containsExactly("TTNội dung", "1Đồng bộ");
    }

    @Test
    @DisplayName("Lưới không có dòng: bảng giữ 1 dòng trống, không in nguyên ${...}")
    void emptyGrid_blanksTemplateRow() throws Exception {
        byte[] template = template(
                table(row("STT", "Tên hàng"), row("${GOODS_ROW_NO}", "${GOODS_NAME}")),
                table(row("TT", "Nội dung"), row("${COST_ROW_NO}", "${COST_WORK_CONTENT}")));
        DocxFillData data = DocxFillData.create()
                .declareGrid("GOODS", List.of("GOODS_ROW_NO", "GOODS_NAME"))
                .addGridRow("GOODS", Map.of("GOODS_ROW_NO", "1", "GOODS_NAME", "Gạo"))
                .declareGrid("COST", List.of("COST_ROW_NO", "COST_WORK_CONTENT"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("STTTên hàng", "1Gạo");
        assertThat(tables.get(1)).containsExactly("TTNội dung", "");
    }

    @Test
    @DisplayName("2 bảng cùng 1 lưới lọc dòng theo ô điều kiện ${?KEY}; ${#} đánh số lại từ 1 trong từng bảng")
    void rowCondition_splitsOneGridIntoTwoTablesWithOwnNumbering() throws Exception {
        byte[] template = template(
                table(row("${#}. ${M_NAME}${?M_A}", "${M_POS}")),
                table(row("${#}. ${M_NAME}${?M_B}", "${M_POS}")));
        DocxFillData data = DocxFillData.create()
                .declareGrid("MEMBERS", List.of("M_NAME", "M_POS", "?M_A", "?M_B"))
                .addGridRow("MEMBERS", Map.of("M_NAME", "An", "M_POS", "Phó CCT", "?M_A", "1", "?M_B", "0"))
                .addGridRow("MEMBERS", Map.of("M_NAME", "Bình", "M_POS", "Thủ kho", "?M_A", "0", "?M_B", "1"))
                .addGridRow("MEMBERS", Map.of("M_NAME", "Chi", "M_POS", "Kế toán trưởng", "?M_A", "1", "?M_B", "false"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("1. AnPhó CCT", "2. ChiKế toán trưởng");
        assertThat(tables.get(1)).containsExactly("1. BìnhThủ kho");
    }

    @Test
    @DisplayName("Không dòng nào qua điều kiện / lưới rỗng: giữ 1 dòng trống, không in nguyên ${?…} / ${#}")
    void rowCondition_noRowPasses_keepsBlankRow() throws Exception {
        byte[] template = template(
                table(row("Nhóm B"), row("${#}. ${M_NAME}${?M_B}")),
                table(row("${#}. ${G_NAME}")));
        DocxFillData data = DocxFillData.create()
                .declareGrid("MEMBERS", List.of("M_NAME", "?M_B"))
                .addGridRow("MEMBERS", Map.of("M_NAME", "An", "?M_B", ""))
                .declareGrid("GOODS", List.of("G_NAME"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("Nhóm B", ". ");
        assertThat(tables.get(1)).containsExactly(". ");
    }

    @Test
    @DisplayName("Bảng không có placeholder của lưới (khối ký) chỉ được thay ô đầu văn bản")
    void nonGridTable_isLeftToDocumentLevelReplace() throws Exception {
        byte[] template = template(
                table(row("${GOODS_NAME}")),
                table(row("Đại diện Cục"), row("${SIGN_CUC}")));
        DocxFillData data = DocxFillData.create()
                .put("SIGN_CUC", "Nguyễn Văn A")
                .addGridRow("GOODS", Map.of("GOODS_NAME", "Gạo"))
                .addGridRow("GOODS", Map.of("GOODS_NAME", "Muối"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("Gạo", "Muối");
        assertThat(tables.get(1)).containsExactly("Đại diện Cục", "Nguyễn Văn A");
    }

    @Test
    @DisplayName("Kiểu cũ (addRow, không khai lưới): chỉ bảng đầu có placeholder được nhân dòng như trước")
    void legacyRows_unchanged() throws Exception {
        byte[] template = template(
                table(row("${STT}", "${GOODS}")),
                table(row("${OTHER}")));
        DocxFillData data = DocxFillData.create()
                .addRow(Map.of("STT", "1", "GOODS", "Gạo tẻ"))
                .addRow(Map.of("STT", "2", "GOODS", "Gạo nếp"));

        List<List<String>> tables = tableTexts(filler.fill(template, data));

        assertThat(tables.get(0)).containsExactly("1Gạo tẻ", "2Gạo nếp");
        assertThat(tables.get(1)).containsExactly("${OTHER}");
        assertThat(data.hasGrids()).isFalse();
    }

    private static byte[] template(Tbl... tables) throws Exception {
        WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
        MainDocumentPart main = pkg.getMainDocumentPart();
        for (Tbl t : tables) {
            main.getContent().add(t);
        }
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        pkg.save(os);
        return os.toByteArray();
    }

    private static Tbl table(Tr... rows) {
        Tbl tbl = WML.createTbl();
        tbl.getContent().addAll(List.of(rows));
        return tbl;
    }

    private static Tr row(String... cells) {
        Tr tr = WML.createTr();
        for (String c : cells) {
            Text text = WML.createText();
            text.setValue(c);
            R r = WML.createR();
            r.getContent().add(text);
            P p = WML.createP();
            p.getContent().add(r);
            Tc tc = WML.createTc();
            tc.getContent().add(p);
            tr.getContent().add(tc);
        }
        return tr;
    }

    private static List<List<String>> tableTexts(byte[] docx) throws Exception {
        WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
        return pkg.getMainDocumentPart().getContent().stream()
                .map(o -> o instanceof jakarta.xml.bind.JAXBElement<?> e ? e.getValue() : o)
                .filter(Tbl.class::isInstance)
                .map(o -> ((Tbl) o).getContent().stream()
                        .map(r -> r instanceof jakarta.xml.bind.JAXBElement<?> e ? e.getValue() : r)
                        .map(DocxTemplateFillerGridTest::text)
                        .toList())
                .toList();
    }

    private static String text(Object node) {
        try {
            java.io.StringWriter w = new java.io.StringWriter();
            TextUtils.extractText(node, w);
            return w.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
