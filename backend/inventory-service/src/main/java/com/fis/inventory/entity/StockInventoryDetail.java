package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Bảng STOCK_INVENTORY_DETAIL — map đúng DDL DB DEV; sổ kho chỉ ghi thêm (append-only), trừ MOVEMENT_STATUS. */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_INVENTORY_DETAIL")
@AllArgsConstructor
@NoArgsConstructor
public class StockInventoryDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_INVENTORY_DETAIL")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_INVENTORY_DETAIL", name = "SEQ_STOCK_INVENTORY_DETAIL", allocationSize = 1)
    @Column(name = "STOCK_INVENTORY_DETAIL_ID")
    private Long stockInventoryDetailId;

    @Column(name = "STOCK_INVENTORY_ID", nullable = false)
    private Long stockInventoryId;

    @Column(name = "SERIAL_NO", length = 100)
    private String serialNo;

    @Column(name = "QTY", precision = 18, scale = 3)
    private BigDecimal qty;

    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "IMPORT_VOUCHER_NO", length = 50)
    private String importVoucherNo;

    @Column(name = "EXPORT_VOUCHER_NO", length = 50)
    private String exportVoucherNo;

    @Column(name = "QUALITY_GRADE")
    private String qualityGrade;

    @Column(name = "WARRANTY_START_DATE")
    private LocalDateTime warrantyStartDate;

    @Column(name = "WARRANTY_END_DATE")
    private LocalDateTime warrantyEndDate;

    @Column(name = "STORAGE_DEADLINE")
    private LocalDateTime storageDeadline;

    @Column(name = "CRITERIA_SET_ID")
    private Long criteriaSetId;

    /** Tích lượng kho sử dụng (m²) — chỉ vật tư; phiếu nhập kho Đã duyệt ghi (config-engine). Thêm 29/10. */
    @Column(name = "USED_AREA", precision = 18, scale = 2)
    private BigDecimal usedArea;

    @Column(name = "NEXT_MAINTENANCE_DATE")
    private LocalDateTime nextMaintenanceDate;

    @Column(name = "SERVICE_COUNT")
    private Long serviceCount;

    @Column(name = "GOODS_CONDITION", length = 20)
    private String goodsCondition;

    @Column(name = "OPENING_QTY", precision = 18, scale = 3)
    private BigDecimal openingQty;

    @Column(name = "OPENING_DATE")
    private LocalDateTime openingDate;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

}
