package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocHeaderDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cùng bộ ca với {@code document-field-dependency.util.spec.ts} bên FE — hai bên phải ra cùng kết quả. */
class DocFieldExpressionEvaluatorTest {

    private static final String VT_XBAN = "GOODS_CLASS = 'VT' AND METHOD = 'XUAT_XBAN'";

    @Test
    void visibleWhen_blankMeansVisible() {
        assertTrue(DocFieldExpressionEvaluator.isVisible(null, Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isVisible("  ", Map.of()));
    }

    @Test
    void visibleWhen_andOrNotIn() {
        assertTrue(DocFieldExpressionEvaluator.isVisible(VT_XBAN, Map.of("GOODS_CLASS", "VT", "METHOD", "XUAT_XBAN")));
        assertFalse(DocFieldExpressionEvaluator.isVisible(VT_XBAN, Map.of("GOODS_CLASS", "VT", "METHOD", "XUAT_BHANH")));
        // AND ưu tiên hơn OR
        assertTrue(DocFieldExpressionEvaluator.isVisible("A = '1' OR B = '1' AND C = '1'",
                Map.of("A", "1", "B", "0", "C", "0")));
        assertFalse(DocFieldExpressionEvaluator.isVisible("NOT A = '1'", Map.of("A", "1")));
        assertTrue(DocFieldExpressionEvaluator.isVisible("A != '1'", Map.of("A", "2")));
        assertFalse(DocFieldExpressionEvaluator.isVisible("A <> '1'", Map.of("A", "1")));
        assertTrue(DocFieldExpressionEvaluator.isVisible("A IN ('x', 'y')", Map.of("A", "y")));
        assertFalse(DocFieldExpressionEvaluator.isVisible("A NOT IN ('x', 'y')", Map.of("A", "y")));
        assertFalse(DocFieldExpressionEvaluator.isVisible("FALSE", Map.of()));
    }

    @Test
    void visibleWhen_missingKeyIsEmptyAndKeyIsCaseInsensitive() {
        assertFalse(DocFieldExpressionEvaluator.isVisible("GOODS_CLASS = 'VT'", Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isVisible("GOODS_CLASS != 'VT'", Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isVisible("goods_class = 'VT'", Map.of("GOODS_CLASS", "VT")));
        assertTrue(DocFieldExpressionEvaluator.isVisible("INSPECTION_KIND = '2'", Map.of("INSPECTION_KIND", "2")));
    }

    @Test
    void visibleWhen_brokenExpressionStaysVisible() {
        assertTrue(DocFieldExpressionEvaluator.isVisible("GOODS_CLASS = ", Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isVisible("(A = '1'", Map.of("A", "0")));
        assertTrue(DocFieldExpressionEvaluator.isVisible("A = '1' )", Map.of("A", "0")));
    }

    @Test
    void visibleWhen_escapedQuote() {
        assertTrue(DocFieldExpressionEvaluator.isVisible("A = 'O''Brien'", Map.of("A", "O'Brien")));
    }

    @Test
    void readonlyWhen() {
        assertFalse(DocFieldExpressionEvaluator.isReadonly(null, Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isReadonly("ALWAYS", Map.of()));
        assertTrue(DocFieldExpressionEvaluator.isReadonly("FORM_MODE = 'EDIT'", Map.of("FORM_MODE", "EDIT")));
        // biểu thức hỏng ⇒ không khoá
        assertFalse(DocFieldExpressionEvaluator.isReadonly("A =", Map.of()));
    }

    @Test
    void defaultExpr_literalsAndFieldCopy() {
        Map<String, String> ctx = Map.of("A", "abc", "EMPTY", " ");
        assertEquals(Optional.of("xin chào"), DocFieldExpressionEvaluator.evalDefault("'xin chào'", ctx, null));
        assertEquals(Optional.of("O'Brien"), DocFieldExpressionEvaluator.evalDefault("'O''Brien'", ctx, null));
        assertEquals(Optional.of("7"), DocFieldExpressionEvaluator.evalDefault("007", ctx, null));
        assertEquals(Optional.of("1.5"), DocFieldExpressionEvaluator.evalDefault("1.50", ctx, null));
        assertEquals(Optional.of("true"), DocFieldExpressionEvaluator.evalDefault("TRUE", ctx, null));
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("NULL", ctx, null));
        assertEquals(Optional.of("abc"), DocFieldExpressionEvaluator.evalDefault("a", ctx, null));
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("EMPTY", ctx, null));
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("a + b", ctx, null));
    }

    @Test
    void defaultExpr_aggregates() {
        Map<String, List<Map<String, String>>> grids = Map.of("GOODS", List.of(
                Map.of("QTY", "1,000.5", "CODE", "A"),
                Map.of("QTY", "2", "CODE", "A"),
                Map.of("QTY", "x", "CODE", "B")));
        assertEquals(Optional.of("3"), DocFieldExpressionEvaluator.evalDefault("ROW_COUNT(GOODS)", Map.of(), grids));
        assertEquals(Optional.of("1002.5"), DocFieldExpressionEvaluator.evalDefault("SUM(GOODS.QTY)", Map.of(), grids));
        assertEquals(Optional.of("2"),
                DocFieldExpressionEvaluator.evalDefault("COUNT_DISTINCT(goods.code)", Map.of(), grids));
        assertEquals(Optional.of("0"), DocFieldExpressionEvaluator.evalDefault("ROW_COUNT(NONE)", Map.of(), grids));
        // sai dạng: ROW_COUNT không nhận cột, SUM bắt buộc cột
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("ROW_COUNT(GOODS.QTY)", Map.of(), grids));
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("SUM(GOODS)", Map.of(), grids));
    }

    @Test
    void buildContext_standardKeysAndFormWins() {
        DocHeaderDto dto = DocHeaderDto.builder().categoryCode("VT").method("XUAT_XBAN").menuCode("M1").build();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, Map.of("METHOD", "FROM_FORM"), "export", false);
        assertEquals("VT", ctx.get("CATEGORY_CODE"));
        assertEquals("VT", ctx.get("CATEGORY_CODES")); // chưa có bean tra AP_DOMAIN ⇒ rơi về mã nhóm
        assertNull(ctx.get("GOODS_CLASS")); // không còn suy theo tiền tố mã
        assertEquals("FROM_FORM", ctx.get("method"));
        assertEquals("M1", ctx.get("MENU_CODE"));
        assertEquals("CREATE", ctx.get("FORM_MODE"));
        assertEquals("WORKFLOW", ctx.get("ENTRY_SOURCE"));
        assertEquals("EXPORT", ctx.get("DIRECTION"));

        DocHeaderDto direct = DocHeaderDto.builder().categoryCode("LUONG_THUC").build();
        Map<String, String> ctx2 = DocFieldExpressionEvaluator.buildContext(direct, Map.of(), "IMPORT", true);
        assertNull(ctx2.get("GOODS_CLASS"));
        assertEquals("LUONG_THUC", ctx2.get("CATEGORY_CODE"));
        assertEquals("EDIT", ctx2.get("FORM_MODE"));
        assertEquals("DIRECT", ctx2.get("ENTRY_SOURCE"));
    }

    @Test
    void buildContext_documentGroupWinsOverClientAttr_andNoCategoryMeansNoKeys() {
        // nhóm của chứng từ quyết định ẩn/hiện ô ở BE ⇒ attrs client gửi không được đè
        DocHeaderDto dto = DocHeaderDto.builder().categoryCode("LT").build();
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, Map.of("category_code", "TỪ_FORM"), "IMPORT", false);
        assertEquals("LT", ctx.get("CATEGORY_CODE"));

        Map<String, String> none = DocFieldExpressionEvaluator.buildContext(DocHeaderDto.builder().build(), Map.of(), "IMPORT", false);
        assertNull(none.get("CATEGORY_CODE"));
        assertNull(none.get("CATEGORY_CODES"));
        assertTrue(DocFieldExpressionEvaluator.isVisible("CATEGORY_CODE = 'LT'", ctx));
    }
}
