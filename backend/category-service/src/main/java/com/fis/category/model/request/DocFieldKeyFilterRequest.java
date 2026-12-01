package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldKeyFilterRequest {

    /** Tìm gần đúng, không phân biệt hoa/thường, quét cả FIELD_KEY lẫn LABEL_VI. */
    private String keyword;

    /** STRING|NUMBER|DATE|BOOLEAN|CODE — rỗng = tất cả. */
    private String dataType;

    /** 1=Hiệu lực, 0=Hết hiệu lực, null = tất cả. */
    private Integer status;
}
