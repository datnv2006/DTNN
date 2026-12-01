package com.fis.configengine.service.validation;

import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.impl.DocAggregateDefaults;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Thanh tổng hợp "Tổng số chỉ tiêu: n · Đạt: n · Không đạt: n" khai bằng DEFAULT_EXPR (cùng cú pháp với FE grid-count-expr.util). */
class DocGridCountExprTest {

    private static final String ALL = "CRITERIA|CRITERIA_SENSORY|CRITERIA_TECH";
    private static final String SUMMARY = "TEXT('Tổng số chỉ tiêu: {COUNT_FILLED(" + ALL
            + ".QUALITY_CRITERIA_ID|CRITERIA_NAME|CRITERIA_VALUE|CRITERIA_RESULT)} · Đạt: {COUNT_IF(" + ALL
            + ".CRITERIA_RESULT, 0)} · Không đạt: {COUNT_IF(" + ALL + ".CRITERIA_RESULT, 1)}')";

    /** Như FE gửi khi chọn Hợp đồng: lưới Quy chuẩn đang ẩn gửi [], dòng trống đã bị lọc hoặc chỉ có ô rỗng. */
    private static Map<String, List<Map<String, String>>> contractGrids() {
        Map<String, String> blank = new HashMap<>();
        blank.put("CRITERIA_NAME", " ");
        blank.put("CRITERIA_RESULT", null);
        return Map.of(
                "CRITERIA", List.of(),
                "CRITERIA_SENSORY", List.of(Map.of("CRITERIA_NAME", "Màu sắc", "CRITERIA_RESULT", "0")),
                "CRITERIA_TECH", List.of(Map.of("CRITERIA_NAME", "Độ ẩm", "CRITERIA_RESULT", "1"),
                        Map.of("CRITERIA_VALUE", "13,5"), blank));
    }

    @Test
    void countIfAndCountFilledSpanSeveralGrids() {
        var grids = contractGrids();
        assertEquals(Optional.of("1"), DocGridCountExpr.eval("COUNT_IF(CRITERIA_SENSORY|CRITERIA_TECH.CRITERIA_RESULT, 0)", Map.of(), grids));
        assertEquals(Optional.of("2"), DocGridCountExpr.eval("count_if(criteria_sensory | criteria_tech.criteria_result, '0', 1)", Map.of(), grids));
        assertEquals(Optional.of("3"), DocGridCountExpr.eval(
                "COUNT_FILLED(CRITERIA_SENSORY|CRITERIA_TECH.CRITERIA_NAME|CRITERIA_VALUE|CRITERIA_RESULT)", Map.of(), grids));
    }

    @Test
    void textBuildsTheSummaryLine() {
        assertEquals(Optional.of("Tổng số chỉ tiêu: 3 · Đạt: 1 · Không đạt: 1"), DocGridCountExpr.eval(SUMMARY, Map.of(), contractGrids()));
        assertEquals(Optional.of("Phiếu P1 có 0 dòng 'QC'"),
                DocGridCountExpr.eval("TEXT('Phiếu {DOC_NO} có {ROW_COUNT(CRITERIA)} dòng ''QC''{EMPTY}')", Map.of("DOC_NO", "P1"), contractGrids()));
    }

    @Test
    void gridMissingFromPartialUpdateKeepsOldValue() {
        assertTrue(DocGridCountExpr.eval(SUMMARY, Map.of(), Map.of("CRITERIA", List.of())).isEmpty());
        assertTrue(DocGridCountExpr.eval("COUNT_IF(KHONG_CO.F, 1)", Map.of(), contractGrids()).isEmpty());
    }

    @Test
    void recognisesOnlyItsOwnSyntax() {
        assertTrue(DocGridCountExpr.handles(" COUNT_FILLED(G1|G2.A|B) "));
        assertTrue(DocGridCountExpr.handles("TEXT('{ROW_COUNT(G)}')"));
        assertFalse(DocGridCountExpr.handles("COUNT_IF(G.F)"));
        assertFalse(DocGridCountExpr.handles("ROW_COUNT(G)"));
        assertTrue(DocFieldExpressionEvaluator.evalDefault(SUMMARY, Map.of(), contractGrids()).isEmpty());
    }

    @Test
    void lockedLabelIsRecalculatedOnSaveAndEditableFieldIsLeftAlone() {
        var types = mock(DocTypeRepository.class);
        var fields = mock(DocTypeFieldRepository.class);
        when(types.findByCodeIgnoreCase("PKTCL")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(
                DocTypeField.builder().fieldKey("CRITERIA_SUMMARY").widget("LABEL").defaultExpr(SUMMARY).status(1).build(),
                DocTypeField.builder().fieldKey("NOTE").widget("INPUT").defaultExpr("COUNT_IF(CRITERIA_TECH.CRITERIA_RESULT, 1)").status(1).build()));
        var result = new DocAggregateDefaults(types, fields)
                .apply("PKTCL", Map.of("CRITERIA_SUMMARY", "FE gửi sai", "NOTE", "tự nhập"), contractGrids());
        assertEquals("Tổng số chỉ tiêu: 3 · Đạt: 1 · Không đạt: 1", result.get("CRITERIA_SUMMARY"));
        assertEquals("tự nhập", result.get("NOTE"));
    }

    /**
     * Container DEV chạy -Xss256k: dạng regex thường của TEXT('…') đệ quy theo từng ký tự ⇒ StackOverflowError với thanh tổng hợp
     * ~300 ký tự (PKNCL lưu 500, 31/10). Chạy trên luồng stack 256 KB như DEV, chuỗi dài gấp nhiều lần vẫn tính được.
     */
    @Test
    void longTextAndValuesDoNotOverflowSmallThreadStack() throws Exception {
        String longText = "TEXT('" + "Tổng số chỉ tiêu ".repeat(200) + "{COUNT_IF(" + ALL + ".CRITERIA_RESULT, ''" + "x".repeat(3000)
                + "'', 1)}')";
        Object[] result = new Object[1];
        Thread t = new Thread(null, () -> {
            try {
                result[0] = DocGridCountExpr.eval(longText, Map.of(), contractGrids()).orElse("");
            } catch (StackOverflowError e) {
                result[0] = e;
            }
        }, "xss256k", 256 * 1024);
        t.start();
        t.join();
        assertEquals("Tổng số chỉ tiêu ".repeat(200) + "1", String.valueOf(result[0]));
    }
}
