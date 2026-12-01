package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-07-21
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WarehouseFilterRequest {

    private String code;
    private String name;
    private String whLevel;
    private Integer status;
    /** Từ khóa quét cả mã + tên. */
    private String keyword;
}
