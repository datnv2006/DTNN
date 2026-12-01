package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Tồn kho ban đầu của Bộ/Ngành — dùng cho cả request (Thêm/Sửa) và response (danh sách/chi tiết).
 *
 * <p>Trường lưu xuống DB: {@code openingDate, goodsId, warehouseId, qty, unitPrice, note}. Các trường còn lại
 * set ở service khi đọc (CHỈ ĐỌC, client gửi lên bị bỏ qua) — bảng không có cột Bộ/Ngành, Danh mục, ĐVT, Giá trị.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStockDto {

    private Long id;

    /**
     * Bộ/Ngành = nút gốc cây kho ({@code WAREHOUSE.PARENT_ID} NULL, {@code WH_LEVEL} NULL). Client gửi kèm khi
     * Thêm/Sửa để service kiểm tra Kho dự trữ / Danh mục hàng có thuộc đúng Bộ này.
     */
    private Long ministryId;
    private String ministryCode;
    private String ministryName;

    /** Thời điểm chốt tồn kho — trong khoảng [hôm nay − N, hôm nay]. */
    private LocalDate openingDate;

    /** Danh mục hàng DTQG — client gửi để kiểm tra Tên hàng thuộc danh mục; khi đọc lấy từ GOODS.GOODS_CATEGORY_ID. */
    private Long goodsCategoryId;
    private String goodsCategoryCode;
    private String goodsCategoryName;

    private Long goodsId;
    private String goodsCode;
    private String goodsName;
    /** Đơn vị tính — GOODS.UOM (mã AP_DOMAIN TYPE=UNIT). */
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị / in; điền khi đọc, không lưu. */
    private String uomName;

    private BigDecimal qty;
    private BigDecimal unitPrice;
    /** Giá trị (đồng) = qty × unitPrice, tính lúc đọc. */
    private BigDecimal totalValue;

    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;

    private String note;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /** {@code false} khi ngày tạo đã quá M ngày — FE ẩn Sửa/Xóa, chỉ còn Xem. */
    private Boolean editable;
}
