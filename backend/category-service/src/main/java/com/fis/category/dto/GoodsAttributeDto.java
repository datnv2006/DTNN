package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * DTO cho danh mục thuộc tính động hàng hóa/VTTB (GOODS_ATTRIBUTE).
 *
 * @author system
 * @since 2026-09-03
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsAttributeDto {
    
    private Long id;
    private String attributeCode;
    private String attributeName;
    private String dataType;
    private String measureUnit;
    private Long goodsCategoryId;
    private String goodsCategoryCode;
    private String goodsCategoryName;
    /** Tên hàng áp dụng (GOODS cấp 2); null = Tất cả. goodsName chỉ để hiển thị, không ghi. */
    private Long goodsId;
    private String goodsName;
    /** Quy cách/chủng loại (GOODS cấp 3, con của goodsId); null = Tất cả. specGoodsName chỉ để hiển thị. */
    private Long specGoodsId;
    private String specGoodsName;
    private String description;
    private Integer isRequired;
    private Integer isSystem;
    private Integer status;

    @Builder.Default
    private List<GoodsAttributeValueDto> values = new ArrayList<>();

    @Builder.Default
    private List<GoodsAttributeAttachmentDto> fileDinhKem = new ArrayList<>();

    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
