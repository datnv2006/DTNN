package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc màn Tồn kho ban đầu của Bộ/Ngành.
 *
 * <p>Bộ/Ngành mặc định (Bộ đầu danh sách) do FE gửi lên; {@code ministryId} null = "Tất cả".</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStockFilterRequest {

    /** Ô tìm nhanh — gần đúng, bỏ dấu: Bộ/Ngành, Danh mục hàng DTQG, Tên hàng, Kho dự trữ. */
    private String keyword;
    /** Nút gốc cây kho của Bộ/Ngành. */
    private Long ministryId;
    private Long goodsCategoryId;
    private Long goodsId;
    /** Kho dự trữ — lọc cả nhánh con của nút này. */
    private Long warehouseId;
    /** Thời điểm chốt tồn kho từ ngày (≥). */
    private LocalDate openingDateFrom;
    /** Thời điểm chốt tồn kho đến ngày (≤). */
    private LocalDate openingDateTo;
}
