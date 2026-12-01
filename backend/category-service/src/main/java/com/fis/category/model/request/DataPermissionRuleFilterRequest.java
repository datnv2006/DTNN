package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-08-04
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DataPermissionRuleFilterRequest {

    private String entityName;
    private Integer status;
    /** Từ khóa quét cả mã + tên rule. */
    private String keyword;
}
