package com.fis.configengine.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Trường đầu form của một loại chứng từ ({@code DOC_TYPE_FIELD} + {@code DOC_FIELD_KEY}), chỉ giữ
 * phần backend cần để kiểm tra dữ liệu. Phần hiển thị (nhãn, widget, bố cục…) FE đọc thẳng từ
 * category-service.
 */
@Data
@NoArgsConstructor
public class DocTypeFieldConfigDto {

    private String fieldKey;

    /** {@code DOC_TYPE_FIELD.VISIBLE_WHEN} — trường ẩn thì không bị kiểm tra luật. Rỗng = luôn hiện. */
    private String visibleWhen;

    /** {@code DOC_TYPE_FIELD.READONLY_WHEN} — trường đang khoá thì backend bỏ giá trị client gửi. */
    private String readonlyWhen;

    /** {@code DOC_TYPE_FIELD.DEFAULT_EXPR} — giá trị mặc định lúc tạo mới khi client để trống. */
    private String defaultExpr;
}
