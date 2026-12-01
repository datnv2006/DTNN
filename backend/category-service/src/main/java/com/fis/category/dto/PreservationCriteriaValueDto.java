package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO cho giá trị của chỉ tiêu kiểu danh sách (PRESERVATION_CRITERIA_VALUE).
 *
 * @author system
 * @since 2026-09-08
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationCriteriaValueDto {

    private Long id;
    private Long criteriaId;
    private String valueCode;
    private String valueLabel;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
