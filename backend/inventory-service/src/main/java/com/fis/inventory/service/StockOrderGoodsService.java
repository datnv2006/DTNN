package com.fis.inventory.service;

import com.fis.inventory.dto.StockOrderGoodsDto;

/** Chi tiết hàng theo Lệnh nhập kho (app mobile — Tra cứu hàng DTQG) — chỉ đọc. */
public interface StockOrderGoodsService {

    /** Các lần nhập thuộc lệnh {@code orderNo}: vị trí, số lượng còn tồn, trạng thái, chất lượng, hạn bảo quản. */
    StockOrderGoodsDto byOrder(String orderNo);
}
