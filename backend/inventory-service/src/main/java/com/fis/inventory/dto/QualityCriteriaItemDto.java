package com.fis.inventory.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** DTO Dòng chỉ tiêu trong bộ chỉ tiêu (QUALITY_CRITERIA_ITEM). */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class QualityCriteriaItemDto {

    private Long itemId;
    private Long criteriaSetId;
    private String itemCode;
    /** Tiêu chuẩn áp dụng — khóa -> REGULATION_TYPES (danh mục QCVN-TCVN); DB không có cột chữ. */
    private Long regulationTypeId;
    private String sectionTitle;
    private String sectionType;
    private String name;
    private String specValue;
    private String condition;
    private String uom;
    private String requirement;
    private String limit1;
    private String limit2;
    private String testMethod;
    private String ruleType;
    private BigDecimal ruleMin;
    private BigDecimal ruleMax;
    private BigDecimal ruleVal;
    private BigDecimal ruleBase;
    private BigDecimal ruleTol;
    private String note;

    // ── Cột của bảng mà DTO chưa lộ ra — bổ sung 2026-09-17 để DTO khớp entity.
    // Chỉ THÊM, không đổi/không xoá nên FE cũ không ảnh hưởng.
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

}
