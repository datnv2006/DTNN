package com.fis.configengine.service.validation;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code APPLY_WHEN} của luật kiểm tra: nhận diện biến {@code STEP} và tính điều kiện (không có ở FE nên tách khỏi bộ ca đối xứng FE). */
class DocFieldExpressionEvaluatorApplyWhenTest {

    @Test
    void mentionsFindsKeyAsIdentifierOnly() {
        assertTrue(DocFieldExpressionEvaluator.mentions("STEP = 'SUBMIT'", "STEP"));
        assertTrue(DocFieldExpressionEvaluator.mentions("step='SUBMIT' AND A = '1'", "STEP"));
        assertTrue(DocFieldExpressionEvaluator.mentions("A = '1' OR STEP IN ('SUBMIT')", "STEP"));
        // chữ nằm trong dấu nháy là giá trị, không phải tên khoá
        assertFalse(DocFieldExpressionEvaluator.mentions("NOTE = 'STEP'", "STEP"));
        // tên khác chỉ chứa STEP không tính
        assertFalse(DocFieldExpressionEvaluator.mentions("STEP_NO = '1'", "STEP"));
        assertFalse(DocFieldExpressionEvaluator.mentions("INSPECTION_KIND = '2'", "STEP"));
    }

    @Test
    void mentionsIsFalseForBlankOrUnreadableExpression() {
        assertFalse(DocFieldExpressionEvaluator.mentions(null, "STEP"));
        assertFalse(DocFieldExpressionEvaluator.mentions("   ", "STEP"));
        assertFalse(DocFieldExpressionEvaluator.mentions("A = 'chưa đóng nháy", "STEP"));
    }

    @Test
    void appliesWhenBlankOrBrokenAppliesRule() {
        assertTrue(DocFieldExpressionEvaluator.appliesWhen(null, Map.of()));
        assertTrue(DocFieldExpressionEvaluator.appliesWhen(" ", Map.of()));
        assertTrue(DocFieldExpressionEvaluator.appliesWhen("STEP = ", Map.of("STEP", "SAVE")));
        assertTrue(DocFieldExpressionEvaluator.appliesWhen("(STEP = 'SUBMIT'", Map.of("STEP", "SAVE")));
    }

    @Test
    void appliesWhenEvaluatesStepAgainstContext() {
        String expr = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'";

        assertTrue(DocFieldExpressionEvaluator.appliesWhen(expr, Map.of("STEP", "SUBMIT", "CRITERIA_BASIS", "STANDARD")));
        assertFalse(DocFieldExpressionEvaluator.appliesWhen(expr, Map.of("STEP", "SAVE", "CRITERIA_BASIS", "STANDARD")));
        assertFalse(DocFieldExpressionEvaluator.appliesWhen(expr, Map.of("STEP", "SUBMIT", "CRITERIA_BASIS", "CONTRACT")));
        // thiếu biến STEP = rỗng (bản chạy lệch phiên bản không truyền STEP): điều kiện submit-only sai, không áp
        assertFalse(DocFieldExpressionEvaluator.appliesWhen(expr, Map.of("CRITERIA_BASIS", "STANDARD")));
    }

    @Test
    void stepConstantsMatchConfiguredValues() {
        assertEquals("STEP", DocFieldExpressionEvaluator.STEP);
        assertEquals("SAVE", DocFieldExpressionEvaluator.STEP_SAVE);
        assertEquals("SUBMIT", DocFieldExpressionEvaluator.STEP_SUBMIT);
    }
}
