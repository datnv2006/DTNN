package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Một dòng nhật ký bảo quản (bảng PRESERVATION_LOG) — bảng con của {@link PreservationBook}.
 *
 * <p>Tương ứng một dòng trên lưới "Nhật ký bảo quản": ngày kiểm tra · người thực hiện ·
 * nội dung kiểm tra · ghi chú &amp; cảnh báo.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "PRESERVATION_LOG")
@AllArgsConstructor
@NoArgsConstructor
public class PreservationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_PRESERVATION_LOG")
    @SequenceGenerator(sequenceName = "SEQ_PRESERVATION_LOG", name = "SEQ_PRESERVATION_LOG", allocationSize = 1)
    @Column(name = "LOG_ID")
    private Long logId;

    /** FK -> PRESERVATION_BOOK.BOOK_ID (raw id, không @ManyToOne — luật dự án §6). */
    @Column(name = "BOOK_ID")
    private Long bookId;

    /**
     * Dòng tồn -> STOCK_INVENTORY (trống nếu ghi theo kho/hàng). DB đổi tên cột từ INVENTORY_LOT_ID (đổi tên cụm
     * INVENTORY_* -> STOCK_*); giữ tên field để không vỡ DTO/FE.
     */
    @Column(name = "STOCK_INVENTORY_ID")
    private Long inventoryLotId;

    /** Điểm kho thực hiện công việc bảo quản. */
    @Column(name = "SITE_ID")
    private Long siteId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    /** Ngày GIỜ kiểm tra (đặc tả 30/09: dd/MM/yyyy HH:mm) — cột Oracle DATE giữ được cả giờ. */
    @Column(name = "LOG_DATE")
    private LocalDateTime logDate;

    /** Loại công việc: thông gió, phun thuốc, kiểm tra định kỳ… */
    @Column(name = "TASK_TYPE", length = 20)
    private String taskType;

    @Column(name = "CONTENT", length = 500)
    private String content;

    @Column(name = "PERFORMER", length = 100)
    private String performer;

    /** Tóm tắt kết quả, vd "8/9 chỉ tiêu đạt" — chi tiết từng chỉ tiêu ở {@link PreservationLogItem}. */
    @Column(name = "RESULT", length = 255)
    private String result;

    /**
     * Loại kiểm tra của lần ghi — mã {@code AP_DOMAIN TYPE=CHECK_TYPE}
     * (NGAY/TUAN/THANG/QUY/NAM/DOT_XUAT). "Kỳ kiểm tra" suy từ cột này + {@link #logDate}.
     */
    @Column(name = "CHECK_TYPE", length = 30)
    private String checkType;

    /** Chức danh / vị trí của người thực hiện. */
    @Column(name = "PERFORMER_POSITION", length = 150)
    private String performerPosition;

    /** Ghi chú / nhận xét của cán bộ kiểm tra. */
    @Column(name = "NOTE", length = 1000)
    private String note;

    /** Kết quả xử lý sự cố — người dùng nhập tay ở popup "Nhập kết quả xử lý sự cố" (So-bao-quan.md 21/10, ≤ 1000 ký tự). */
    @Lob
    @Column(name = "INCIDENT_HANDLING")
    private String incidentHandling;

    /** Ô "Có sự cố" người dùng tick ở popup Ghi chép (không suy từ Kết quả kiểm tra): 1 = có, 0 = không. Thêm 22/10 */
    @Column(name = "HAS_INCIDENT")
    private Integer hasIncident;

    /** Phạm vi xử lý sự cố: IN_AUTHORITY (Trong thẩm quyền chi cục) / OUT_AUTHORITY (Ngoài thẩm quyền Chi cục). Thêm 22/10 */
    @Column(name = "INCIDENT_SCOPE", length = 20)
    private String incidentScope;

    /** Hình thức trình cấp trên — chỉ khi OUT_AUTHORITY: TO_TRINH (Tờ trình) / CONG_VAN (Công văn). Thêm 22/10 */
    @Column(name = "INCIDENT_SUBMIT_FORM", length = 20)
    private String incidentSubmitForm;

    /**
     * Đối tượng có sự cố (CHỈ Sổ Vật tư - thiết bị, So-bao-quan.md 28/10): GOODS = chính hàng hóa của sổ · ACCESSORY = một phụ
     * kiện của hàng hóa. NULL = chưa nhập kết quả xử lý hoặc sổ Lương thực/Muối. Thêm 29/10
     */
    @Column(name = "INCIDENT_TARGET", length = 10)
    private String incidentTarget;

    /** Id phụ kiện có sự cố — CHỈ khi {@code INCIDENT_TARGET = ACCESSORY}; nối mềm tới Danh sách bộ phận/phụ kiện. Thêm 29/10 */
    @Column(name = "INCIDENT_ACCESSORY_ID")
    private Long incidentAccessoryId;

    /** "Tên (Mã)" phụ kiện LƯU SẴN lúc nhập — phụ kiện sau này hết hiệu lực / đổi tên thì dòng cũ vẫn hiện đúng. Thêm 29/10 */
    @Column(name = "INCIDENT_ACCESSORY_NAME", length = 260)
    private String incidentAccessoryName;

    /** Số lượng hàng hóa / phụ kiện có sự cố — tùy chọn, có thì là số nguyên &gt; 0. Thêm 29/10 */
    @Column(name = "INCIDENT_QTY", precision = 12)
    private Long incidentQty;

    /** Thời điểm Lưu kết quả xử lý: HAS_INCIDENT = 1 và NULL = Đang xử lý; khác NULL = Đã xử lý. Thêm 22/10 */
    @Column(name = "INCIDENT_RESOLVED_AT")
    private LocalDateTime incidentResolvedAt;

    /** Người nhập kết quả xử lý sự cố. Thêm 22/10 */
    @Column(name = "INCIDENT_RESOLVED_BY", length = 100)
    private String incidentResolvedBy;

    /** Lý do hủy ghi chép đã ký (bắt buộc khi Hủy). Thêm 12/10 */
    @Column(name = "CANCEL_REASON", length = 3000)
    private String cancelReason;

    /** Người hủy. Thêm 12/10 */
    @Column(name = "CANCELLED_BY", length = 100)
    private String cancelledBy;

    /** Thời điểm hủy - NULL = Đã duyệt, khác NULL = Đã hủy. Thêm 12/10 */
    @Column(name = "CANCELLED_AT")
    private LocalDateTime cancelledAt;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
