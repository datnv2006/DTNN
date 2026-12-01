package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dữ liệu Thêm mới / Sửa một bản ghi Nhập hàng từ các Bộ/Ngành. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryImportRequest {

    private String ministryCode;
    private LocalDate importDate;
    private String method;
    private Long goodsCategoryId;
    private Long goodsId;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private Long warehouseId;
    private String note;
    /** Tập File đính kèm cuối cùng của bản ghi; DOCUMENT đã upload, gắn bằng DOCUMENT_LINK. */
    private List<MinistryFileRequest> files;
}
