package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Một bản ghi Xuất hàng từ các Bộ/Ngành (= một dòng STOCK_MOVEMENT EXPORT). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryExportDto {
    private Long movementId;
    private String ministryCode;
    private String ministryName;
    private LocalDate movementDate;
    private String method;
    private String methodName;
    private Long goodsCategoryId;
    private String goodsCategoryLabel;
    private Long goodsId;
    private String goodsLabel;
    private String uom;
    /** Số lượng xuất, luôn dương (sổ kho lưu âm). */
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    private Long warehouseId;
    private String warehouseLabel;
    private String description;
    /** Chỉ có ở màn Xem / sau khi lưu (tên file + Nội dung); danh sách chỉ có {@link #documentCount}. */
    private List<MinistryFileDto> files;
    private int documentCount;
    /** Quá hạn M ngày kể từ ngày tạo lần đầu: khóa Sửa/Xóa. */
    private boolean locked;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
