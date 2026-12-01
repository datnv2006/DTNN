package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một cấu hình "Lấy dữ liệu ngoài" (DOC_TYPE_LOOKUP) trả kèm khung form: nhập/đổi
 * {@code triggerField} thì FE gọi {@code POST /business-minutes/lookup} rồi điền các ô trong {@code fillFields}.
 * KHÔNG trả mã điểm kết nối, đường dẫn JSON hay địa chỉ API ra client.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFormLookupRenderDto {
    private String triggerField;
    /** KEEP_SNAPSHOT | REFETCH | ASK — khi mở SỬA chứng từ đã lập. */
    private String onEditMode;
    /** FILL_IF_EMPTY | OVERWRITE. */
    private String fillMode;
    /** Điều kiện áp dụng (APPLY_WHEN); trống = luôn chạy. */
    private String applyWhen;
    /** FIELD_KEY các ô sẽ được điền (theo SORT_ORDER của ánh xạ). */
    private List<String> fillFields;
}
