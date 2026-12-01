package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Một dòng "Bảng chi tiết" của Thẻ kiểm kê (STOCK_LEDGER).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class StockLedgerDto {

    private Long ledgerId;
    /** Mặt hàng → GOODS */
    private Long goodsId;
    /** Tên hàng — chép từ GOODS lúc lưu */
    private String goodsName;
    /** Mã số — chép từ GOODS lúc lưu */
    private String goodsCode;
    /** ĐVT — mã AP_DOMAIN TYPE=UNIT */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;
    /** Đơn giá của dòng — 1 thẻ có thể kiểm soát nhiều đơn giá, mỗi (mặt hàng, đơn giá) một dòng */
    private BigDecimal unitPrice;
    /** Số lượng tồn (hệ thống tính) — BE lấy từ tồn kho, chốt lúc lưu */
    private BigDecimal bookQty;
    /** Số lượng tồn (thực tế kiểm kê) — người dùng nhập, bắt buộc, không âm */
    private BigDecimal actualQty;
}
