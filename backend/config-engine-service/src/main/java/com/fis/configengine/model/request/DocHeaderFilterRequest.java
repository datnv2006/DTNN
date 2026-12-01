package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Bộ lọc tìm kiếm Biên bản nhập/xuất hàng.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocHeaderFilterRequest {

    private String direction;
    /** Ô "Tìm nhanh" — OR trên các cột IN_QUICK_SEARCH của loại chứng từ; chưa cấu hình thì số biên bản / số công văn / số hợp đồng. */
    private String keyword;
    private String docNo;
    private Long orderId;
    /** Loại biên bản (20 mã) — mỗi tab con của màn nhập hàng ứng với một mã. */
    private String docTypeCode;
    /** Loại kiểm tra — ô người dùng chọn. Đổi tên từ `phase` 2026-09-13 (cột INSPECTION_KIND). */
    private String inspectionKind;
    /** Giai đoạn 1/2 của biên bản nghiệm thu chất lượng kho (mẫu CT29), cột STAGE_NO. */
    private Integer stageNo;
    private Integer planYear;
    private String approvalStatus;
    private Long orgUnitId;
    /** Trục "loại hàng" — ID trong danh mục GOODS_CATEGORY, KHÔNG còn là enum FOOD/SALT/MATERIAL. */
    private Long goodsCategoryId;
    /**
     * Nhóm hàng của màn Kiểm tra chất lượng — mã loại hàng (GOODS_CATEGORY.CATEGORY_CODE) như LT / MUOI. Lọc theo
     * hàng của hợp đồng gắn với chứng từ; bỏ trống = không lọc.
     */
    private String goodsGroup;
    /**
     * Quý (Định kỳ) — chỉ lấy chứng từ có ô {@code INSPECTION_PERIOD_NO} ở DOC_ATTR bằng số này ("1".."12"; màn Kiểm tra
     * chất lượng gửi 1..4). Bỏ trống = không lọc.
     */
    private String inspectionPeriodNo;
    /** Ngày kiểm tra (Đột xuất, {@code yyyy-MM-dd}) — chỉ lấy chứng từ có ô {@code INSPECTION_FROM_DATE} đúng ngày này. */
    private String inspectionDate;
    /**
     * Trạng thái duyệt cần LOẠI khỏi danh sách (vd {@code ["DaHuy"]}: màn Kiểm tra chất lượng không hiện bản Đã hủy).
     * Bỏ trống = không loại; vẫn cộng với {@link #approvalStatus} / ô lọc nâng cao Trạng thái.
     */
    private List<String> excludeApprovalStatuses;
    /** Hình thức: BIDDING | DIRECT | ... (trục HÌNH THỨC của màn Nhập hàng) */
    private String method;
    /** Quy trình của tổ hợp Loại hàng × Hình thức đang chọn (MENU_ITEM_PROCESS.PROCESS_KEY) — so với DOC_HEADER.PROCESS_KEY ghim lúc tạo. */
    private String processKey;
    /**
     * {@code true} ⇒ mỗi dòng trả kèm {@code attrLabels}: tên của các cột ô chọn (Chi cục · Điểm kho · Kho · Ngăn/Lô…) thay vì
     * mã/ID — cần kèm docTypeCode. Bỏ trống = không tra (danh sách nhập giữ cách hiện cũ).
     */
    private Boolean withLabels;
    /** Khối lọc nâng cao theo cấu hình DOC_TYPE_LIST_COL — cần kèm docTypeCode. AND giữa các ô. */
    private List<DocFieldFilter> fieldFilters;
}
