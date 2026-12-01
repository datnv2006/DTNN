package com.fis.inventory.service.impl;

import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.StockMovementDetail;
import com.fis.inventory.entity.Warehouse;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Dữ liệu danh mục đã nạp THEO LÔ cho một trang bản ghi (không N+1) — nguồn chung để dựng DTO của Nhập và Xuất.
 *
 * @param firstLine         dòng chi tiết đầu tiên của mỗi phiếu (mỗi bản ghi Bộ/Ngành chỉ có một mặt hàng)
 * @param ministryOfWarehouse warehouseId → mã Bộ (nút gốc cây kho)
 * @param uomNames          mã ĐVT → tên ĐVT
 */
record MinistryLookup(Map<Long, StockMovementDetail> firstLine, Map<Long, Goods> goods,
                      Map<Long, GoodsCategory> categories, Map<Long, Warehouse> warehouses,
                      Map<Long, String> ministryOfWarehouse, Map<String, String> ministryNames,
                      Map<String, String> methodNames, Map<String, String> uomNames, int lockDays) {

    Goods goodsOf(StockMovement m) {
        return goods.get(m.getGoodsId());
    }

    GoodsCategory categoryOf(StockMovement m) {
        Goods g = goodsOf(m);
        return g == null ? null : categories.get(g.getGoodsCategoryId());
    }

    Warehouse warehouseOf(StockMovement m) {
        return warehouses.get(m.getWarehouseId());
    }

    /** Bộ/Ngành của bản ghi = nút gốc của kho (không suy từ danh mục hàng). */
    String ministryCode(StockMovement m) {
        return ministryOfWarehouse.get(m.getWarehouseId());
    }

    String ministryName(StockMovement m) {
        String code = ministryCode(m);
        return code == null ? null : ministryNames.get(code);
    }

    String methodName(StockMovement m) {
        return methodNames.get(m.getMethod());
    }

    /** Đơn giá của dòng chi tiết đầu tiên (đơn giá nhập, hoặc đơn giá xuất đã ghi trên phiếu). */
    BigDecimal unitPrice(StockMovement m) {
        StockMovementDetail line = firstLine.get(m.getMovementId());
        return line == null ? null : line.getUnitPrice();
    }

    /** Số lượng luôn dương (sổ kho lưu xuất là số âm). */
    BigDecimal qty(StockMovement m) {
        return m.getTotalQty() == null ? null : m.getTotalQty().abs();
    }

    BigDecimal amount(StockMovement m) {
        BigDecimal qty = qty(m);
        BigDecimal price = unitPrice(m);
        return qty == null || price == null ? null : qty.multiply(price);
    }

    String uomName(StockMovement m) {
        Goods g = goodsOf(m);
        return g == null || g.getUom() == null ? null : uomNames.get(g.getUom());
    }

    boolean locked(StockMovement m) {
        return MinistryDates.isLocked(m.getCreatedAt(), lockDays);
    }
}
