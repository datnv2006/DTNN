package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsComponentDto {

    private Long id;
    /** ACCESSORY / PART */
    private String componentType;
    private Long goodsId;
    /** Chỉ đọc — set tay ở service. */
    private String goodsCode;
    private String goodsName;
    private String code;
    private String name;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
