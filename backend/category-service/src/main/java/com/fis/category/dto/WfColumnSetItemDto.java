package com.fis.category.dto;

import lombok.Data;

/**
 * Một cột trong bộ cột danh sách.
 *
 * @author system
 * @since 2026-08-21
 */
@Data
public class WfColumnSetItemDto {

    private Long id;

    /** Thứ tự cột từ trái sang, đánh từ 1. */
    private Integer sortOrder;

    /** Tên trường trong DTO. Tiền tố {@code _} = cột giá trị cố định. */
    private String fieldKey;

    /** Key i18n của nhãn cột. */
    private String labelKey;

    /** Key i18n của giá trị cố định (chỉ với cột tiền tố {@code _}). */
    private String staticLabelKey;

    private Integer isBadge;

    private Integer isDate;

    /** Tab con đích khi bấm vào ô; rỗng = cột thường. */
    private String linkTabId;
}
