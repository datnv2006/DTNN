package com.fis.inventory.model.repo;

import java.math.BigDecimal;

/**
 * Một dòng kết quả của truy vấn tổng hợp tồn — {@code StockLedgerRepository#sumApprovedMovementQtyByGoodsAndPrice},
 * {@code #sumOpeningQtyByGoodsAndPrice}, {@code #sumMovementUntil}, {@code #sumOpeningQtyForGoods}.
 *
 * @param goodsId   mặt hàng
 * @param unitPrice đơn giá
 * @param qty       Σ số lượng nhập − Σ số lượng xuất
 */
public record StockQtySum(Long goodsId, BigDecimal unitPrice, BigDecimal qty) {
}
