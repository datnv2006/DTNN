package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng dữ liệu phẳng xuất Excel Tra cứu nhật ký bảo quản (tra-cuu-nhat-ky-bao-quan.md:145).
 * Mỗi dòng = 1 biên bản/phiếu HOẶC 1 ghi chép sổ bảo quản của một lô hàng.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PreservationDiaryFlatRow {

    /** 1. Điểm kho */
    private String siteName;

    /** 2. Nhà kho */
    private String buildingName;

    /** 3. Ngăn / Lô */
    private String lotName;

    /** 4. Loại hàng DTQG */
    private String goodsCategoryName;

    /** 5. Tên hàng hóa */
    private String goodsName;

    /** 6. Loại kiểm tra */
    private String inspectionKind;

    /** 7. Loại biên bản / phiếu */
    private String docType;

    /** 8. Số biên bản / phiếu */
    private String docNo;

    /** 9. Kỳ ghi chép (sổ bảo quản) */
    private String logPeriod;

    /** 10. Phân hệ */
    private String subsystem;

    /** 11. Ngày lập / kiểm tra */
    private String docDate;

    /** 12. Người lập / kiểm tra */
    private String creator;

    /** 13. Nội dung */
    private String content;

    /** 14. Kết quả */
    private String result;

    /** 15. Trạng thái */
    private String approvalStatus;
}
