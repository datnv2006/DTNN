package com.fis.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Chi tiết hàng theo một Lệnh nhập kho (app mobile — Tra cứu hàng DTQG, hanx chốt 17/10/2026): mỗi dòng = một lần nhập
 * ({@code STOCK_MOVEMENT} IMPORT đã duyệt) thuộc lệnh, kèm vị trí, số lượng còn tồn, trạng thái, chất lượng, hạn bảo quản.
 *
 * @param orderId DOC_HEADER_ID của lệnh nhập kho
 * @param orderNo số lệnh nhập kho
 * @param items   các lần nhập thuộc lệnh, mới nhất trước
 */
public record StockOrderGoodsDto(Long orderId, String orderNo, List<Item> items) {

    /**
     * @param importedQty     số lượng nhập của lần nhập
     * @param remainingQty    số lượng của lần nhập này còn nằm trong kho (chưa xuất, không đang đi bảo hành)
     * @param goodsCondition  NORMAL / WARNING / NEAR_EXPIRY / EXPIRED / OUT_FOR_SERVICE / EXPORTED
     * @param quality         kết luận phiếu kiểm nghiệm / kiểm tra chất lượng đã duyệt mới nhất, hoặc phẩm cấp đã ghi
     * @param storageDeadline hạn bảo quản: đã ghi ở tồn chi tiết, hoặc ngày nhập + thời hạn lưu kho của mặt hàng
     * @param deadlineSource  RECORDED (đã ghi) / DERIVED (tự tính) / null (không đủ dữ liệu)
     * @param matchedBy       ORDER (phiếu nhập gắn đúng lệnh) / DECISION (phiếu cũ chưa gắn lệnh — suy qua QĐ có 1 lệnh)
     */
    public record Item(Long movementId, String voucherNo, LocalDate importDate, Long goodsId, String goodsCode,
                       String goodsName, String goodsCategoryName, String uom, Long warehouseId, String branchName,
                       String siteName, String buildingName, String compartmentName, String lotName,
                       BigDecimal importedQty, BigDecimal remainingQty, String goodsCondition,
                       String goodsConditionLabel, String quality, LocalDate storageDeadline, String deadlineSource,
                       String matchedBy) {
    }
}
