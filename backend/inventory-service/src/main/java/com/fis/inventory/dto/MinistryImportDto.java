package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Một bản ghi Nhập hàng từ các Bộ/Ngành (một phiếu IMPORT trong sổ kho). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryImportDto {
    private Long id;
    private String ministryCode;
    private String ministryName;
    private LocalDate importDate;
    private String method;
    private String methodName;
    private Long goodsCategoryId;
    private String goodsCategoryCode;
    private String goodsCategoryName;
    private Long goodsId;
    private String goodsCode;
    private String goodsName;
    private String uom;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String note;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
    /** true khi Ngày tạo cũ hơn M ngày — FE ẩn Sửa/Xóa, BE từ chối ghi. */
    private boolean locked;
    /** Chỉ có ở màn Xem / sau khi lưu; danh sách không nạp. */
    private List<MinistryFileDto> files;
}
