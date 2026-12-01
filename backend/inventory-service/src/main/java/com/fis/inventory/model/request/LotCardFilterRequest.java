package com.fis.inventory.model.request;

import lombok.Data;

import java.time.LocalDate;

/**
 * Vùng lọc màn Thẻ lô hàng (the-lo-hang.md §Vùng lọc): Loại hàng ở khung đầu trang + khoảng Ngày bắt đầu nhập + nút cây kho.
 */
@Data
public class LotCardFilterRequest {
    /** Loại hàng đang chọn ở khung đầu trang — bắt buộc (cột Khối lượng/Số bao hay Số lượng/ĐVT tùy loại). */
    private Long goodsCategoryId;
    /** Ngày bắt đầu nhập của thẻ từ ngày (gồm cả ngày này); trống = không chặn dưới. */
    private LocalDate fromDate;
    /** Ngày bắt đầu nhập của thẻ đến ngày (gồm cả ngày này); trống = không chặn trên. */
    private LocalDate toDate;
    /** Nút cây Danh mục kho (Chi cục → Lô) — lấy các lô thuộc nút; trống = Tất cả. */
    private Long warehouseId;
}
