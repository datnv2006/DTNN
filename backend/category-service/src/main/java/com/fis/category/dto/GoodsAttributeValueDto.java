package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO cho giá trị của thuộc tính kiểu danh sách (GOODS_ATTRIBUTE_VALUE).
 *
 * @author system
 * @since 2026-09-03
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsAttributeValueDto {

    private Long id;
    private Long attributeId;
    private String valueCode;
    private String valueLabel;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
