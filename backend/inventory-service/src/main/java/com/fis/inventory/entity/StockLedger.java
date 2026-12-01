package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Dòng của sổ/thẻ kho (bảng STOCK_LEDGER), con của {@link StockCard} qua {@code STOCK_CARD_ID}.
 *
 * <p>Thẻ kiểm kê: danh sách hàng do hệ thống lấy từ Thẻ kho, có {@code GOODS_ID}; tên/mã/ĐVT chép từ
 * GOODS lúc lưu. Tồn hệ thống tính ở {@code BOOK_QTY} (= Tồn của Thẻ kho gần nhất), người dùng chỉ nhập
 * Số lượng tồn thực tế kiểm kê ở {@code ACTUAL_QTY}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_LEDGER")
@AllArgsConstructor
@NoArgsConstructor
public class StockLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_LEDGER")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_LEDGER", name = "SEQ_STOCK_LEDGER", allocationSize = 1)
    @Column(name = "LEDGER_ID")
    private Long ledgerId;

    @Column(name = "STOCK_CARD_ID", nullable = false)
    private Long stockCardId;

    /** Thẻ kho: Ngày nhập/xuất (phiếu nhập = Ngày nhập kho) */
    @Column(name = "TXN_DATE")
    private LocalDate txnDate;

    @Column(name = "TXN_DOC_NO", length = 30)
    private String txnDocNo;

    @Column(name = "DOC_TYPE_ID")
    private Long docTypeId;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "GOODS_NAME", length = 255)
    private String goodsName;

    @Column(name = "GOODS_CODE", length = 50)
    private String goodsCode;

    /** Mã AP_DOMAIN TYPE=UNIT (tham chiếu mềm) */
    @Column(name = "UOM", length = 30)
    private String uom;

    @Column(name = "IN_QTY", precision = 18, scale = 3)
    private BigDecimal inQty;

    @Column(name = "OUT_QTY", precision = 18, scale = 3)
    private BigDecimal outQty;

    /** Đơn giá của dòng hàng trên phiếu (Thẻ kho); null ở Thẻ kiểm kê — đơn giá nằm ở {@link StockCard}. */
    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "BOOK_QTY", precision = 18, scale = 3)
    private BigDecimal bookQty;

    @Column(name = "ACTUAL_QTY", precision = 18, scale = 3)
    private BigDecimal actualQty;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
