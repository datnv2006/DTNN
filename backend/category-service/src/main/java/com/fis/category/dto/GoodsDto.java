package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO Danh mục hàng hóa (GOODS).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsDto {

    private Long id;
    private String code;
    private String name;
    private Integer manageSerial;
    private String description;
    private String symbol;
    private String uom;
    private String managingLevel;
    /** Quy chuẩn, tiêu chuẩn — khoá tới REGULATION_TYPES. Đổi 2026-09-13 từ chuỗi standardSpec. */
    private Long regulationTypeId;
    private String insuranceGroup;
    private String scope;
    private Integer sortOrder;
    private Integer status;
    private String riceType;
    private String brokenRate;
    private String preservationMethod;
    private Long storageDuration;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /** Loai hang hoa - khoa toi GOODS_CATEGORY. Them 2026-09-08, thay dan cho truong chuoi. */
    private Long goodsCategoryId;
    private Long parentId;
}
