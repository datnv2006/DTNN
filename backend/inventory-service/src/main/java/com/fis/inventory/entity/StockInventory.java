package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bảng STOCK_INVENTORY — map đúng DDL DB DEV; sổ kho chỉ ghi thêm (append-only), trừ MOVEMENT_STATUS. */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_INVENTORY")
@AllArgsConstructor
@NoArgsConstructor
public class StockInventory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_INVENTORY")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_INVENTORY", name = "SEQ_STOCK_INVENTORY", allocationSize = 1)
    @Column(name = "STOCK_INVENTORY_ID")
    private Long stockInventoryId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "TOTAL_QTY", precision = 18, scale = 3)
    private BigDecimal totalQty;

    @Column(name = "HOLD_QTY", precision = 18, scale = 3)
    private BigDecimal holdQty;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

}
