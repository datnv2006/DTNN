package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sổ kho / Thẻ kho / Thẻ kiểm kê (bảng STOCK_CARD) — phân biệt bằng {@code CARD_TYPE}
 * (STOCK_BOOK · STOCK_CARD · COUNT_CARD). Dòng chi tiết ở {@link StockLedger}.
 *
 * <p>Map ĐỦ mọi cột theo `database/schema-oracle.sql` (kể cả cột màn Thẻ kiểm kê chưa dùng) — CLAUDE.md §6.
 * 7 cột luồng duyệt/nội dung thêm theo `migrate-the-kho-duyet-260918.sql`.</p>
 *
 * <p>Thẻ kiểm kê: Loại hàng (trục tách màn Lương thực·Muối / Vật tư) KHÔNG có cột riêng và
 * {@code GOODS_ID} để NULL — suy qua dòng chi tiết {@code STOCK_LEDGER.GOODS_ID → GOODS.GOODS_CATEGORY_ID}
 * (dòng lấy từ tồn kho của Lô theo Loại hàng, xem {@code StockCardServiceImpl}).</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "STOCK_CARD")
@AllArgsConstructor
@NoArgsConstructor
public class StockCard {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_STOCK_CARD")
    @SequenceGenerator(sequenceName = "SEQ_STOCK_CARD", name = "SEQ_STOCK_CARD", allocationSize = 1)
    @Column(name = "STOCK_CARD_ID")
    private Long stockCardId;

    /** STOCK_BOOK (sổ) | STOCK_CARD (thẻ kho) | COUNT_CARD (thẻ kiểm kê) */
    @Column(name = "CARD_TYPE", length = 20, nullable = false)
    private String cardType;

    @Column(name = "CARD_NO", length = 30, nullable = false)
    private String cardNo;

    @Column(name = "DOC_TYPE_ID")
    private Long docTypeId;

    /** Nút kho sâu nhất (Lô); Chi cục/Điểm kho/Nhà kho/Ngăn suy ngược theo cây */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "PERIOD_YEAR")
    private Integer periodYear;

    /** Ngày lập thẻ */
    @Column(name = "CARD_DATE")
    private LocalDate cardDate;

    @Column(name = "KEEPER", length = 100)
    private String keeper;

    @Column(name = "QUALITY_GRADE", length = 255)
    private String qualityGrade;

    /** Tồn đầu kỳ — STOCK_BOOK */
    @Column(name = "OPENING_STOCK", precision = 18, scale = 3)
    private BigDecimal openingStock;

    /** Đơn giá nhập của lô trên thẻ — COUNT_CARD */
    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "COUNT_DECISION_NO", length = 30)
    private String countDecisionNo;

    /** Thời điểm kiểm kê (ngày + giờ) — COUNT_CARD */
    @Column(name = "CUTOFF_TIME")
    private LocalDateTime cutoffTime;

    @Column(name = "COUNT_BOARD", length = 255)
    private String countBoard;

    /** Trạng thái luồng duyệt (AP_DOMAIN TYPE=APPROVAL_STATUS) — KHÁC cờ {@code STATUS} */
    @Column(name = "APPROVAL_STATUS", length = 30)
    private String approvalStatus;

    /** INTERNAL (trong hệ thống) | EXTERNAL (bên ngoài) */
    @Column(name = "SIGN_SUBMIT_MODE", length = 20)
    private String signSubmitMode;

    @Column(name = "EXT_APPROVAL_NO", length = 50)
    private String extApprovalNo;

    @Column(name = "EXT_APPROVAL_DATE")
    private LocalDate extApprovalDate;

    /** Ngày ký số/duyệt — set khi APPROVAL_STATUS chuyển DaDuyet (cả 2 luồng trình ký) */
    @Column(name = "APPROVED_DATE")
    private LocalDate approvedDate;

    /**
     * Username người bấm Phê duyệt gần nhất — chỉ người này được Hủy (quy-uoc-ql-nk.md). NULL khi trình duyệt
     * bên ngoài hoặc thẻ duyệt trước khi có cột: không chặn Hủy.
     */
    @Column(name = "APPROVED_BY", length = 100)
    private String approvedBy;

    /** Lý do Từ chối — bắt buộc nhập ở popup Từ chối */
    @Column(name = "REJECT_REASON", length = 1000)
    private String rejectReason;

    /** Ngày Từ chối */
    @Column(name = "REJECTED_DATE")
    private LocalDate rejectedDate;

    /** Lý do Hủy văn bản — bắt buộc nhập ở popup Hủy */
    @Column(name = "CANCEL_REASON", length = 1000)
    private String cancelReason;

    /** Ngày Hủy văn bản */
    @Column(name = "CANCELLED_DATE")
    private LocalDate cancelledDate;

    /** Diễn giải cấp THẺ — khác {@code STOCK_LEDGER.DESCRIPTION} (diễn giải từng dòng) */
    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    /** Số phiếu nhập/xuất gắn với Thẻ kho — bản sao, liên kết thật ở DOC_CROSS_REF */
    @Column(name = "VOUCHER_NO", length = 50)
    private String voucherNo;

    /** IMPORT | EXPORT — Loại phiếu của Thẻ kho */
    @Column(name = "VOUCHER_DIRECTION", length = 20)
    private String voucherDirection;

    /** Cờ hoạt động 1/0 */
    @Column(name = "STATUS", length = 1)
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
