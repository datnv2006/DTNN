package com.fis.category.service;

import com.fis.category.dto.partner.PartnerStockLotDto;

import java.util.List;

/**
 * API Nhập-Xuất-Tồn kho cung cấp cho Liên danh (STT I.1).
 *
 * @since 22/10/2026
 */
public interface PartnerStockService {

    /**
     * Tồn theo lô tại ngày tra cứu.
     *
     * @param warehouseCode mã điểm kho (hoặc nút kho bất kỳ — lấy cả nhánh con); null = mọi kho
     * @param goodsCode     mã hàng; null = mọi hàng
     * @param date          ngày tra cứu yyyy-MM-dd; trống = hôm nay; sai định dạng hoặc năm ngoài 1900–2100 thì 400
     */
    List<PartnerStockLotDto> stockLots(String warehouseCode, String goodsCode, String date);
}
