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
public class DocTypeFilterRequest {

    private String code;
    private String name;
    private Integer status;
    /** Từ khóa quét cả mã + tên + ký hiệu. */
    private String keyword;
    /** NONE|IN|OUT|TRANSFER|ADJUST — bộ lọc "Tác động kho" (đặc tả mục 6). */
    private String stockEffect;
    /** Mã AP_DOMAIN TYPE=DOC_GROUP — lấy các loại chứng từ của MỘT tab. */
    private String docGroup;
}
