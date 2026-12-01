package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.StockInventoryDto;
import com.fis.inventory.dto.StockInventorySerialDto;
import com.fis.inventory.model.request.StockInventoryFilterRequest;

/**
 * Tra cứu hàng tồn kho (tra-cuu-hang-ton-kho.md) — chỉ đọc.
 */
public interface StockInventoryLookupService {

    /** Vùng E: danh sách tồn theo (mặt hàng × nút kho), phân trang đếm từ 1. */
    PageableResponse<StockInventoryDto> search(SearchRequest<StockInventoryFilterRequest> request);

    /** Vùng F: serial còn trong kho của một dòng tồn, phân trang riêng. */
    PageableResponse<StockInventorySerialDto> serials(Long stockInventoryId, int page, int size);

    /** Xuất danh sách theo đúng điều kiện đang áp dụng. */
    byte[] export(SearchRequest<StockInventoryFilterRequest> request);
}
