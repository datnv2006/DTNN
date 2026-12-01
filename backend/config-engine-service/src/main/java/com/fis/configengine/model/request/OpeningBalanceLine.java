package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Một dòng số dư khởi tạo: vị trí (Ngăn hoặc Lô — nút sâu nhất) × mặt hàng × đơn giá. Dùng cho cả lưu, đọc và nhập Excel.
 * {@code id} = {@code STOCK_INVENTORY_DETAIL_ID} của dòng đã lưu; NULL = dòng mới.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpeningBalanceLine {

    private Long id;
    /** Ngăn hoặc Lô ({@code WAREHOUSE_ID}). */
    private Long warehouseId;
    private Long goodsId;
    private BigDecimal unitPrice;
    private BigDecimal qty;
    /** Tích lượng kho sử dụng (m²) — chỉ hàng thuộc loại cấu hình {@code AREA_CATEGORY_CODES}. */
    private BigDecimal usedArea;
    /** Chỉ đọc: số dư đã phát sinh xuất / giữ hàng ⇒ không sửa, không xóa được. */
    private Boolean consumed;
    /** Chỉ đọc: số dòng Excel của dòng nhập từ file (để báo lỗi); khi lưu bỏ qua. */
    private Integer rowNo;
}
