package com.fis.inventory.service;

import com.fis.inventory.dto.StockLotGoodsDto;

/** Tra hàng thực trong Lô kho cho form chứng từ động (Phiếu kiểm tra chất lượng) — chỉ đọc. */
public interface StockLotLookupService {

    /**
     * @param lotIds         Lô kho, cách nhau dấu phẩy ({@code LOT_ID} có thể chọn nhiều); giá trị sai bị bỏ qua
     * @param inspectionKind Loại kiểm tra ({@code INSPECTION_KIND}); trống hoặc {@code 0} (Trước khi nhập kho, hàng chưa
     *                       vào kho, Tên hàng lấy theo hợp đồng) ⇒ không tra
     * @return mặt hàng nhiều nhất trong các lô; object rỗng khi không tra được
     */
    StockLotGoodsDto lotGoods(String lotIds, String inspectionKind);
}
