package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Kết quả một lần lấy dữ liệu ngoài: FIELD_KEY → giá trị đã biến đổi (TRANSFORM), chưa áp FILL_MODE. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocLookupResultDto {
    private String triggerField;
    /** FILL_IF_EMPTY | OVERWRITE — FE áp lúc điền vì chỉ FE biết ô nào đang trống. */
    private String fillMode;
    private Map<String, Object> values;
}
