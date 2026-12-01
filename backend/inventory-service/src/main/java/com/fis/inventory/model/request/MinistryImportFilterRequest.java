package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Điều kiện lọc danh sách Nhập hàng từ các Bộ/Ngành. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MinistryImportFilterRequest {

    /** Tìm nhanh, bỏ dấu, theo Bộ/Ngành · Danh mục hàng · Tên hàng · Kho dự trữ. */
    private String keyword;
    private String ministryCode;
    private String method;
    private Long goodsCategoryId;
    private Long goodsId;
    private Long warehouseId;
    private LocalDate importDateFrom;
    private LocalDate importDateTo;
}
