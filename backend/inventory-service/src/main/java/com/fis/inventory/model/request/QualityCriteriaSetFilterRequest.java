package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Bộ lọc tìm kiếm Bộ chỉ tiêu chất lượng.
 *
 * <p>Dùng chung cho 2 màn "Chỉ tiêu chất lượng" và "Chỉ tiêu kho" — hai màn chỉ khác
 * {@code criteriaGroup} (HANG so với KHO, chốt 2026-09-12) mà FE luôn gửi kèm.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class QualityCriteriaSetFilterRequest {

    /** Ô "Tìm nhanh" — OR mã bộ chỉ tiêu / tên bộ chỉ tiêu. */
    private String keyword;
    /** Nhóm bộ chỉ tiêu: HANG | KHO. Mã cũ được service quy về HANG. */
    private String criteriaGroup;
    /** Loại hàng — id trong danh mục GOODS_CATEGORY. */
    private Long goodsCategoryId;
    /** Mặt hàng — id trong danh mục GOODS (ô "Tên hàng hóa"). */
    private Long goodsId;
    /**
     * Các mặt hàng cấp cuối thuộc NODE đang chọn trên cây Loại hàng → Tên hàng (node lá = 1 id, node cha = mọi lá con).
     * {@code null} = chưa chọn node (không lọc); danh sách RỖNG = node không có mặt hàng nào nên không trả dòng nào.
     */
    private List<Long> goodsIds;
    /** Điều kiện áp dụng: APPLY_COND: 0 Nhập hàng | 1 Xuất hàng (mã cũ NhapHang | XuatHang vẫn đọc được). */
    private String applyScope;
    /** 1 = hiệu lực, 0 = hết hiệu lực — lọc theo Ngày hết hiệu lực so với ngày hiện tại (không đọc cột STATUS). */
    private Integer status;
}
