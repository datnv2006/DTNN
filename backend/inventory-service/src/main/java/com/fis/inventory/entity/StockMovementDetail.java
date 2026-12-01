package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bảng STOCK_MOVEMENT_DETAIL — map đúng DDL DB DEV; sổ kho chỉ ghi thêm (append-only), trừ MOVEMENT_STATUS. */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_MOVEMENT_DETAIL")
@AllArgsConstructor
@NoArgsConstructor
public class StockMovementDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_MOVEMENT_DETAIL")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_MOVEMENT_DETAIL", name = "SEQ_STOCK_MOVEMENT_DETAIL", allocationSize = 1)
    @Column(name = "MOVEMENT_DETAIL_ID")
    private Long movementDetailId;

    @Column(name = "MOVEMENT_ID", nullable = false)
    private Long movementId;

    @Column(name = "STOCK_INVENTORY_DETAIL_ID")
    private Long stockInventoryDetailId;

    @Column(name = "SERIAL_NO", length = 100)
    private String serialNo;

    @Column(name = "QTY", precision = 18, scale = 3)
    private BigDecimal qty;

    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    /** Phần tích lượng kho sử dụng (m²) biến động này cộng vào dòng tồn chi tiết — có dấu cùng QTY. Thêm 29/10. */
    @Column(name = "USED_AREA", precision = 18, scale = 2)
    private BigDecimal usedArea;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

}
