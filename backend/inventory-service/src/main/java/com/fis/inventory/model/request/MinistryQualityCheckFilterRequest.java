package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Bộ lọc tìm kiếm kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MinistryQualityCheckFilterRequest {

    /** Tìm nhanh theo mã bộ, số biên bản, người kiểm tra, mô tả trạng thái hoặc ghi chú. */
    private String keyword;
    private String ministryCode;
    private Long goodsCategoryId;
    private Long goodsId;
    private Long warehouseId;
    private String inspectionKind;
    private LocalDate checkDateFrom;
    private LocalDate checkDateTo;
    private String inspectorName;
    private String minutesNo;
    private String checkResult;
}
