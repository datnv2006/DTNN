package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Bộ lọc danh sách Xuất hàng từ các Bộ/Ngành. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class MinistryExportFilterRequest {

    /** Tìm nhanh theo Bộ/Ngành, Danh mục hàng DTQG, Tên hàng, Kho dự trữ. */
    private String keyword;
    /** Trống = mọi Bộ/Ngành DTQG (chỉ chọn ở Lọc nâng cao). */
    private String ministryCode;
    private Long goodsCategoryId;
    private Long goodsId;
    private Long warehouseId;
    /** Mã loại xuất (XUAT_*). */
    private String method;
    private LocalDate dateFrom;
    private LocalDate dateTo;
}
