package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class StrategicDto {

    private Long strategicId;
    private String code;
    private String name;

    /**  raw id tham chiếu GOODS_CATEGORY.*/
    private Long categoryCode;

    /** UI cần hiển thị thêm loại hàng hóa*/
    private String categoryName;

    /**  raw id tham chiếu GOODS.*/
    private Long goodsId;

    /** UI cần hiển thị thêm tên hàng hóa*/
    private String goodsName;

    /** UI cần hiển thị thêm mã hàng hóa*/
    private String goodsCode;

    private Integer planningYear;
    private LocalDate startingFrom;
    private LocalDate startingTo;

    /**  raw id tham chiếu WAREHOUSE.*/
    private Long responsibleUnit;

    /** UI cần hiển thị thêm tên đơn vị phụ trách*/
    private String responsibleUnitName;

    private BigDecimal reserveTarget;
    private String content;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}

