package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Một dòng "Bảng chi tiết" của Thẻ kho (STOCK_LEDGER) — lấy theo hàng hóa của phiếu, readonly.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BinCardLineDto {

    private Long ledgerId;
    /** Mặt hàng → GOODS (khớp theo mã số dòng phiếu; null nếu danh mục không có mã đó) */
    private Long goodsId;
    private String goodsName;
    /** Mã số */
    private String goodsCode;
    /** ĐVT — mã AP_DOMAIN TYPE=UNIT */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;
    /** Đơn giá của dòng hàng trên phiếu */
    private BigDecimal unitPrice;
    /** Số lượng nhập/xuất */
    private BigDecimal qty;
    /** Tồn sau phát sinh */
    private BigDecimal stockQty;
}
