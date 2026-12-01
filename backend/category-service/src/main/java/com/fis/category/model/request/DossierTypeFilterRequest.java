package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-07-28
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DossierTypeFilterRequest {

    private String code;
    private String name;
    private Integer status;
    /** Từ khóa quét cả mã + tên. */
    private String keyword;
}
