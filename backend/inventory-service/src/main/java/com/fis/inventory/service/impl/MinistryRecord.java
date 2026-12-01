package com.fis.inventory.service.impl;

import com.fis.inventory.model.request.MinistryExportReq;
import com.fis.inventory.model.request.MinistryImportRequest;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Dữ liệu một bản ghi Nhập/Xuất Bộ/Ngành ở dạng chung — request của form, dòng Excel đều quy về đây để dùng chung
 * một bộ luật kiểm tra và một đường ghi sổ.
 *
 * @param date   Ngày nhập hoặc Ngày xuất
 * @param method Mã Loại nhập (NHAP_*) hoặc Loại xuất (XUAT_*)
 */
record MinistryRecord(String ministryCode, LocalDate date, String method, Long goodsCategoryId, Long goodsId,
                      BigDecimal qty, BigDecimal unitPrice, Long warehouseId, String note) {

    static MinistryRecord of(MinistryImportRequest r) {
        return new MinistryRecord(r.getMinistryCode(), r.getImportDate(), r.getMethod(), r.getGoodsCategoryId(),
                r.getGoodsId(), r.getQty(), r.getUnitPrice(), r.getWarehouseId(), r.getNote());
    }

    static MinistryRecord of(MinistryExportReq r) {
        return new MinistryRecord(r.getMinistryCode(), r.getMovementDate(), r.getMethod(), r.getGoodsCategoryId(),
                r.getGoodsId(), r.getQty(), r.getUnitPrice(), r.getWarehouseId(), r.getDescription());
    }
}
