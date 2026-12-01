package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Điều kiện tìm kiếm màn Điểm kết nối.
 *
 * @author system
 * @since 2026-09-23
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EndpointConfigFilterRequest {

    private String code;
    private String name;
    /** INTERNAL_LOOKUP · EXTERNAL_LOOKUP · EXTERNAL_SEND · EXTERNAL_SYNC. */
    private String endpointType;
    private Integer active;
    /** Từ khóa quét cả mã, tên và địa chỉ gốc. */
    private String keyword;
}
