package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bộ lọc bảng + xuất danh sách của màn "Import báo cáo chất lượng theo tháng".
 *
 * <p>{@code goodsId} (tên hàng trên cây) và kỳ là BẮT BUỘC; ô tìm nhanh + Lọc nâng cao ghép AND (md dòng 14-15).</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class QualityMonthlyResultFilterRequest {

    /** Tên hàng đang chọn trên cây. */
    private Long goodsId;
    private Integer periodYear;
    private Integer periodMonth;

    /** Ô tìm nhanh: Điểm kho, Kho, Ngăn/lô (tên hoặc mã), Tên hàng — gần đúng, bỏ dấu. */
    private String keyword;

    /** Lọc nâng cao — Chi cục (đúng chữ hiển thị). */
    private String branchName;
    /** Lọc nâng cao — Điểm kho (đúng chữ hiển thị "Mã - Tên"). */
    private String siteLabel;
    /** Lọc nâng cao — Tên hàng. */
    private String goodsName;
}
