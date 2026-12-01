package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/** Bộ lọc tìm kiếm Sổ theo dõi bảo quản. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PreservationBookFilterRequest {

    /** Ô "Tìm nhanh" — theo đặc tả: chỉ 2 field Số sổ và Loại hàng. */
    private String keyword;
    /** Điểm kho dự trữ — lọc cả cây con vì sổ gắn vào nút Lô/Ngăn, không gắn vào điểm kho. */
    private Long siteId;
    /** Ô "Số lô/ngăn/kho" — khớp gần đúng theo TÊN nút kho của sổ. */
    private String binName;
    private String keeper;
    /** Khoảng "Số lượng" của lô hàng ghi trên sổ. */
    private java.math.BigDecimal qtyFrom;
    private java.math.BigDecimal qtyTo;
    /** Ô "Số lượng" của lọc nâng cao (So-bao-quan.md): MỘT ô chữ, khớp chứa — FE đã chuẩn hóa số vi-VN về dạng 1500 / 12.5. */
    private String qtyKeyword;
    private String qualitySpec;
    private String preservationMethod;
    private Long warehouseId;
    private Long goodsCategoryId;
    /**
     * Thanh chọn CỤM "Loại hàng" (Lương thực / Muối / Vật tư - thiết bị, đặc tả 30/09): FE gửi các
     * loại hàng thuộc cụm đang chọn. Null = không lọc theo cụm; rỗng = cụm không có loại hàng nào.
     */
    private List<Long> goodsCategoryIds;
    /** Ô "Tên hàng" — khớp gần đúng theo tên mặt hàng của sổ. */
    private String goodsName;
    /** Ô "Loại kiểm tra" — khớp nếu sổ có ÍT NHẤT 1 lần ghi chép đúng loại kiểm tra. */
    private String checkType;
    /** Trạng thái sổ: 2 Chưa mở / 1 Đang mở / 0 Đã đóng (lọc nhận cả mã cũ chua-mo / da-mo / da-dong). */
    private String logStatus;
    private String approvalStatus;
    /** Khoảng "thời gian nhập kho" của lô hàng ghi trên sổ. */
    private LocalDate fromDate;
    private LocalDate toDate;
    /** Mã loại chứng từ (DOC_TYPE_CODE) lọc biên bản khi xuất nhật ký bảo quản. */
    private String docTypeCode;
    /** Loại kiểm tra (INSPECTION_KIND_LT / _VT: 0 Trước khi nhập kho, 2 Định kỳ, 3 Đột xuất...) lọc biên bản và sổ. */
    private String inspectionKind;
}
