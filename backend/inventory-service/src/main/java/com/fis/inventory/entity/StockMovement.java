package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bảng STOCK_MOVEMENT — map đúng DDL DB DEV; sổ kho chỉ ghi thêm (append-only), trừ MOVEMENT_STATUS. */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_MOVEMENT")
@AllArgsConstructor
@NoArgsConstructor
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_MOVEMENT")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_MOVEMENT", name = "SEQ_STOCK_MOVEMENT", allocationSize = 1)
    @Column(name = "MOVEMENT_ID")
    private Long movementId;

    @Column(name = "STOCK_INVENTORY_ID", nullable = false)
    private Long stockInventoryId;

    @Column(name = "MOVEMENT_TYPE", length = 20)
    private String movementType;

    @Column(name = "TOTAL_QTY", precision = 18, scale = 3)
    private BigDecimal totalQty;

    @Column(name = "BALANCE_AFTER", precision = 18, scale = 3)
    private BigDecimal balanceAfter;

    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "QUALITY_GRADE")
    private String qualityGrade;

    @Column(name = "METHOD", length = 30)
    private String method;

    @Column(name = "VOUCHER_ID")
    private Long voucherId;

    @Column(name = "FROM_MOVEMENT_ID")
    private Long fromMovementId;

    @Column(name = "ORDER_ID")
    private Long orderId;

    @Column(name = "DECISION_ID")
    private Long decisionId;

    @Column(name = "APPROVED_AT")
    private LocalDateTime approvedAt;

    @Column(name = "MOVEMENT_DATE")
    private LocalDateTime movementDate;

    @Column(name = "DESCRIPTION", length = 3000)
    private String description;

    @Column(name = "MOVEMENT_STATUS", length = 20, nullable = false)
    private String movementStatus;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

}
