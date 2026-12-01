package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sổ theo dõi bảo quản — Mẫu M05-HD (bảng PRESERVATION_BOOK).
 *
 * <p>Mỗi sổ gắn với MỘT lô hàng ở một vị trí kho; nhật ký từng lần bảo quản nằm ở bảng con
 * {@link PreservationLog}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "PRESERVATION_BOOK")
@AllArgsConstructor
@NoArgsConstructor
public class PreservationBook {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_PRESERVATION_BOOK")
    @SequenceGenerator(sequenceName = "SEQ_PRESERVATION_BOOK", name = "SEQ_PRESERVATION_BOOK", allocationSize = 1)
    @Column(name = "BOOK_ID")
    private Long bookId;

    /**
     * Số quyết định nhập — ô dẫn trang bìa của bản 06/10–13/10. Từ 14/10 nguồn của sổ là {@link #contractNo}; cột này chỉ
     * còn ở sổ lập trước đó (không bắt buộc, không xóa để sổ cũ vẫn đọc được). Cùng kiểu {@code DOC_HEADER.DOC_NO} của
     * QĐ nhập, không FK.
     */
    @Column(name = "DECISION_NO", length = 50)
    private String decisionNo;

    /**
     * Số hợp đồng — ô dẫn trang bìa, bắt buộc (BA 14/10, câu 16, thay {@link #decisionNo}). Chọn hợp đồng thì Loại hàng +
     * Tên hàng + 4 ô tách tự điền theo dòng hàng của hợp đồng. Nối mềm {@code SYNC_CONTRACT.CONTRACT_NO}, không FK.
     */
    @Column(name = "CONTRACT_NO", length = 50)
    private String contractNo;

    /** Số sổ, duy nhất (UK_PRESERVATION_BOOK_1). */
    @Column(name = "BOOK_NO", length = 50, nullable = false)
    private String bookNo;

    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    /**
     * Lô hàng tồn gắn với sổ -> STOCK_INVENTORY (nếu sổ bám theo một lô cụ thể). DB đổi tên cột từ INVENTORY_LOT_ID (đổi tên cụm
     * INVENTORY_* -> STOCK_*); giữ tên field để không vỡ DTO/FE.
     */
    @Column(name = "STOCK_INVENTORY_ID")
    private Long inventoryLotId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "KEEPER_USER_ID")
    private Long keeperUserId;

    /** Tên thủ kho ghi trên sổ (giữ cả khi tài khoản người dùng đổi). */
    @Column(name = "KEEPER", length = 150)
    private String keeper;

    /** Cán bộ kiểm tra - tự điền theo tài khoản đăng nhập lúc lập sổ. Thêm 12/10 */
    @Column(name = "INSPECTOR_USER_ID")
    private Long inspectorUserId;

    /** Họ tên cán bộ kiểm tra chép lại lúc lập sổ. Thêm 12/10 */
    @Column(name = "INSPECTOR", length = 150)
    private String inspector;

    @Column(name = "QTY", precision = 18, scale = 3)
    private BigDecimal qty;

    @Column(name = "UOM", length = 30)
    private String uom;

    @Column(name = "IMPORT_FROM_DATE")
    private LocalDate importFromDate;

    @Column(name = "IMPORT_TO_DATE")
    private LocalDate importToDate;

    /** Quy cách chất lượng của lô hàng. */
    @Column(name = "QUALITY_SPEC", length = 500)
    private String qualitySpec;

    @Column(name = "PRESERVATION_METHOD", length = 255)
    private String preservationMethod;

    @Column(name = "APPROVAL_STATUS", length = 30)
    private String approvalStatus;

    @Column(name = "SIGN_SUBMIT_MODE", length = 20)
    private String signSubmitMode;

    @Column(name = "EXT_APPROVAL_NO", length = 50)
    private String extApprovalNo;

    @Column(name = "EXT_APPROVAL_DATE")
    private LocalDate extApprovalDate;

    @Lob
    @Column(name = "NOTE")
    private String note;

    /**
     * Trạng thái sổ — mã {@code AP_DOMAIN TYPE=LOG_STATUS}: {@code 2} Chưa mở (bìa chưa duyệt) /
     * {@code 1} Đang mở (bìa đã duyệt, được thêm ghi chép) / {@code 0} Đã đóng. Dữ liệu chưa chuyển mã còn
     * {@code chua-mo} / {@code da-mo} / {@code da-dong} — đọc được, chỉ ghi mã mới.
     */
    @Column(name = "LOG_STATUS", length = 20)
    private String logStatus;

    /**
     * Khoá object ĐẦY ĐỦ bản PDF hiện hành của trang bìa (M05-HD): đóng băng lúc Gửi duyệt trong hệ thống, mỗi cấp
     * ký số ghi đè bằng bản đã ký chồng (fis-approval) ⇒ sổ Đã duyệt = file ký cuối cùng. NULL khi chưa trình,
     * gửi duyệt bên ngoài, hoặc sổ trình trước 17/10/2026.
     */
    @Column(name = "CURRENT_FILE_KEY", length = 500)
    private String currentFileKey;

    /** Thời điểm đóng sổ gần nhất. */
    @Column(name = "CLOSED_AT")
    private LocalDateTime closedAt;

    /** Thời điểm mở lại sổ gần nhất. */
    @Column(name = "REOPENED_AT")
    private LocalDateTime reopenedAt;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
