package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Thêm/Sửa một bản ghi Xuất hàng từ các Bộ/Ngành; kiểm tra bắt buộc làm ở service để thông báo đúng nguyên văn BA. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryExportReq {

    private String ministryCode;
    private LocalDate movementDate;
    private String method;
    /** Danh mục hàng DTQG — như màn Nhập, để kiểm tra Tên hàng thuộc đúng danh mục đã chọn. */
    private Long goodsCategoryId;
    private Long goodsId;
    private Long warehouseId;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private String description;
    /** Tập File đính kèm cuối cùng của bản ghi; DOCUMENT đã upload, gắn bằng DOCUMENT_LINK. */
    private List<MinistryFileRequest> files;
}
