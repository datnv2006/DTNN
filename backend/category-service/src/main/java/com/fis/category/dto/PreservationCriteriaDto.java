package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * DTO cho danh mục chỉ tiêu sổ bảo quản (PRESERVATION_CRITERIA).
 *
 * @author system
 * @since 2026-09-08
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationCriteriaDto {

    private Long id;
    private String criteriaCode;
    private String criteriaName;
    private Long goodsCategoryId;
    private Long goodsId;
    private String goodsClassName;
    private String goodsName;
    private String checkType;
    private String checkTypeName;
    private String indicatorType;
    private String indicatorTypeName;
    private Long regulationTypeId;
    private String regulationName;
    private String dataType;
    private String measureUnit;
    private String description;
    private Integer isRequired;
    private Integer isSystem;
    private Integer status;

    @Builder.Default
    private List<PreservationCriteriaValueDto> values = new ArrayList<>();

    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
