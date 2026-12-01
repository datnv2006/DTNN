package com.fis.configengine.service.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** SOURCE_FIRST(): ô chọn lưới do giao diện chọn sẵn lựa chọn đầu tiên — BE nhận diện, không tự điền giá trị. */
class DocFieldExpressionEvaluatorSourceFirstTest {

    @Test
    void nhanDienKhongPhanBietHoaThuong() {
        assertTrue(DocFieldExpressionEvaluator.isSourceFirst(" source_first ( ) "));
        assertFalse(DocFieldExpressionEvaluator.isSourceFirst("SOURCE_VALUE()"));
        assertFalse(DocFieldExpressionEvaluator.isSourceFirst(null));
        assertFalse(DocFieldExpressionEvaluator.isSourceDefault("SOURCE_FIRST()"));
    }

    @Test
    void evalDefaultKhongTuDien() {
        assertEquals(Optional.empty(), DocFieldExpressionEvaluator.evalDefault("SOURCE_FIRST()", Map.of("SOURCE_FIRST", "x"), null));
    }
}
