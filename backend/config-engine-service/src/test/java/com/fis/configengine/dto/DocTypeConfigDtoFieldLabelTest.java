package com.fis.configengine.dto;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Nhãn cột lưới có biến {@code {FIELD_KEY}} (FE thay theo ô đầu form): câu báo lỗi của BE không được lộ dấu ngoặc nhọn. */
class DocTypeConfigDtoFieldLabelTest {

    private static DocTypeConfigDto config(String label) {
        DocTypeConfigDto dto = new DocTypeConfigDto();
        dto.setLabelByFieldKey(Map.of("SUCTION_TIME", label));
        return dto;
    }

    @Test
    void variableWithFallbackShowsFallback() {
        assertEquals("Thời điểm hút khí lô/ngăn thóc (gạo) chênh lệch",
                config("Thời điểm hút khí lô/ngăn {GOODS_CATEGORY:lower|thóc (gạo)} chênh lệch").fieldLabel("SUCTION_TIME"));
    }

    @Test
    void variableWithoutFallbackIsDropped() {
        assertEquals("Đại diện", config("Đại diện {ORG_UNIT_ID}").fieldLabel("SUCTION_TIME"));
        assertEquals("SUCTION_TIME", config("{ORG_UNIT_ID}").fieldLabel("SUCTION_TIME"));
    }

    @Test
    void plainLabelUnchanged() {
        assertEquals("Chênh lệch (mm) $1", config("Chênh lệch (mm) $1").fieldLabel("SUCTION_TIME"));
        assertEquals("OTHER", config("x").fieldLabel("OTHER"));
    }
}
