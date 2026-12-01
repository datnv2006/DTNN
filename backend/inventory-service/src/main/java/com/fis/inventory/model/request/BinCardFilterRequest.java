package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm Thẻ kho.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BinCardFilterRequest {

    /** Trục loại hàng của màn (Loại hàng của phiếu gắn thẻ) — null thì không lọc */
    private Long goodsCategoryId;
    /** Ô "Tìm nhanh" — tên hàng, số phiếu */
    private String keyword;
    /** Tên hàng của dòng chi tiết (chứa, không phân biệt hoa thường) */
    private String goodsName;
    /** Loại phiếu: IMPORT | EXPORT */
    private String voucherDirection;
    /** Số phiếu (chứa) */
    private String voucherNo;
    private String approvalStatus;
    /** Ngày lập thẻ từ (bao gồm) */
    private LocalDate cardDateFrom;
    /** Ngày lập thẻ đến (bao gồm) */
    private LocalDate cardDateTo;
    /** Đơn vị/vị trí lưu kho (nút cây kho bất kỳ cấp) — thẻ của nút đó và mọi nút con; null thì không lọc */
    private Long warehouseId;
}
