package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Dữ liệu kiểm tra chất lượng hàng DTQG của bộ, ngành. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class MinistryQualityCheckDto {

    private Long checkId;
    private String ministryCode;
    private String ministryName;
    private Long goodsCategoryId;
    private String goodsCategoryName;
    private Long goodsId;
    private String goodsName;
    private String uom;
    private Long warehouseId;
    private String warehouseName;
    private String inspectionKind;
    private LocalDate checkDate;
    private String inspectorName;
    private String minutesNo;
    private String checkResult;
    private String statusDesc;
    private String note;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
    private List<MinistryQualityCheckAttachmentDto> attachments;
}
