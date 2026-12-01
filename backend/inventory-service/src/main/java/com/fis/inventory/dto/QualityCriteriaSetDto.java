package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** DTO Bộ chỉ tiêu chất lượng (QUALITY_CRITERIA_SET) — dùng cho dropdown danh mục. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class QualityCriteriaSetDto {

    private Long criteriaSetId;
    private String criteriaCode;
    private String criteriaSetName;
    private String criteriaGroup;
    private Long goodsCategoryId;
    /** Tên loại hàng — CHỈ ĐỌC, service tra từ GOODS_CATEGORY; gửi lên bị bỏ qua. */
    private String goodsCategoryName;
    private Long goodsId;
    private String goodsName;
    /**
     * Mã hàng DTQG của mặt hàng — CHỈ ĐỌC, service tra từ GOODS. Đây là "Mã bộ chỉ tiêu" hiển thị trên màn Yêu cầu về
     * nhà kho (md 12/10; có thể lặp giữa các bộ cùng một mặt hàng); {@link #criteriaCode} là mã nội bộ duy nhất.
     */
    private String goodsCode;
    private Long warehouseTypeId;
    /** Điều kiện áp dụng: APPLY_COND: 0 Nhập hàng | 1 Xuất hàng (mã cũ NhapHang | XuatHang vẫn đọc được). */
    private String applyScope;
    private String riceType;
    private String brokenRate;
    private String version;
    private LocalDate effectiveDate;
    private LocalDate expiryDate;
    private String legalDoc;
    private String note;
    private Integer status;

    /** Hình thức bảo quản (QUALITY_CRITERIA_SET_METHOD) — chỉ nhóm KHO dùng. */
    private List<String> preservationMethods;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
