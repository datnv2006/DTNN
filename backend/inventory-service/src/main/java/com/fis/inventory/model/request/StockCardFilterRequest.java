package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm Thẻ kiểm kê.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class StockCardFilterRequest {

    /** Trục loại hàng của màn — bắt buộc phía FE, null thì không lọc */
    private Long goodsCategoryId;
    /** Ô "Tìm nhanh" — số thẻ / diễn giải / tên hàng / mã số của dòng */
    private String keyword;
    /** Tên hàng của dòng chi tiết (chứa, không phân biệt hoa thường) */
    private String goodsName;
    /** Điểm kho (WH_LEVEL=SITE) — BE đổi thành các Lô con */
    private Long siteId;
    /** Nhà kho (WH_LEVEL=BUILDING) — BE đổi thành các Lô con */
    private Long buildingId;
    private String approvalStatus;
    /** Thời điểm kiểm kê từ ngày (bao gồm) */
    private LocalDate cutoffFrom;
    /** Thời điểm kiểm kê đến ngày (bao gồm cả ngày) */
    private LocalDate cutoffTo;
}
