package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Tồn kho ban đầu của Bộ/Ngành (bảng OPENING_STOCK, tên cũ MINISTRY_STOCK_ENTRY — đổi 23/10).
 * Mỗi dòng = 1 mặt hàng tại 1 kho, ghi kèm 1 biến động {@code STOCK_MOVEMENT} loại {@code OPENING}.
 *
 * <p>Không có cột Bộ/Ngành, Danh mục hàng, ĐVT, Giá trị — đều suy ra khi đọc:
 * Bộ/Ngành = nút gốc cây kho của {@code WAREHOUSE_ID} ({@code PARENT_ID} NULL, {@code WH_LEVEL} NULL);
 * Danh mục hàng = {@code GOODS.GOODS_CATEGORY_ID}; ĐVT = {@code GOODS.UOM}; Giá trị = {@code QTY × UNIT_PRICE}.</p>
 *
 * <p>Khoá Sửa/Xoá M ngày tính theo {@code CREATED_AT} (ngày nhập bản ghi lần đầu), KHÔNG theo {@code OPENING_DATE}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "OPENING_STOCK")
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStock {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_OPENING_STOCK")
    @SequenceGenerator(sequenceName = "SEQ_OPENING_STOCK", name = "SEQ_OPENING_STOCK", allocationSize = 1)
    @Column(name = "OPENING_STOCK_ID")
    private Long id;

    /** Thời điểm chốt tồn kho — = STOCK_MOVEMENT.MOVEMENT_DATE của dòng OPENING; áp khoảng N ngày */
    @Column(name = "OPENING_DATE", nullable = false)
    private LocalDate openingDate;

    /** Tên hàng (GOODS, SCOPE='BO_NGANH'), chọn được mọi cấp cây hàng */
    @Column(name = "GOODS_ID", nullable = false)
    private Long goodsId;

    /** Kho dự trữ — nút trong cây con dưới nút gốc Bộ/Ngành */
    @Column(name = "WAREHOUSE_ID", nullable = false)
    private Long warehouseId;

    /** Số tồn kho, > 0 */
    @Column(name = "QTY", nullable = false, precision = 18, scale = 3)
    private BigDecimal qty;

    /** Đơn giá (đồng), > 0 — chép xuống STOCK_INVENTORY_DETAIL / STOCK_MOVEMENT_DETAIL.UNIT_PRICE */
    @Column(name = "UNIT_PRICE", nullable = false, precision = 18, scale = 2)
    private BigDecimal unitPrice;

    /** Ghi chú — form giới hạn 1000 ký tự */
    @Column(name = "NOTE", length = 3000)
    private String note;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    /** Ngày nhập bản ghi lần đầu — mốc tính khoá M ngày, không đổi khi sửa */
    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
