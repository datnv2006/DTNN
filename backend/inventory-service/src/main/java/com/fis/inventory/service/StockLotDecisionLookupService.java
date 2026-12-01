package com.fis.inventory.service;

import com.fis.inventory.dto.StockLotDecisionDto;

/** Tra Số quyết định nhập kho của Lô cho form chứng từ động (Biên bản lấy mẫu) — chỉ đọc. */
public interface StockLotDecisionLookupService {

    /**
     * @param lotId Lô kho ({@code LOT_ID}); giá trị không phải số bị bỏ qua
     * @return Số quyết định ghi trên Biên bản nhập đầy kho mới nhất của Lô (không tính Từ chối / Đã hủy); object rỗng khi
     * không tra được
     */
    StockLotDecisionDto importDecision(String lotId);
}
