package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một cột trên màn danh sách tra cứu — cấu hình riêng cho chính chứng từ này (tab
 * "Màn danh sách").
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeListColDto {

    private Long docTypeListColId;
    private String fieldKey;
    private String label;
    private Integer sortOrder;
    private Integer isSortable;
    private Integer isDefault;
    private Integer widthPx;
    private Integer inQuickSearch;
    private Integer inAdvFilter;
    private String filterOp;
    private Integer filterSortOrder;
    private String filterLabel;
    private String clickAction;
    private String clickTarget;
    private String visibleWhen;
    private String filterWhen;
    private Integer status;
}
