package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocFieldKeyDto {

    private Long docFieldKeyId;
    private String fieldKey;
    private String labelVi;
    private String dataType;
    private String storage;
    private String linkType;
    private String sourceKind;
    private String sourceRef;
    private Integer showInList;
    private String clickAction;
    private String clickTarget;
    private String description;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    /**
     * Số loại chứng từ đang dùng khoá này (cột "Dùng ở" trên màn danh sách) — đếm distinct
     * {@code DOC_TYPE_FIELD.DOC_TYPE_ID} khớp {@code FIELD_KEY} này (cả trường đầu form lẫn cột
     * lưới). KHÔNG map qua MapStruct — set tay ở service.
     */
    private Integer usedCount;
}
