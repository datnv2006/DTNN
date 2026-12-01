package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Biên bản nhập/xuất hàng (bảng BUSINESS_MINUTES). Với luồng nhập hàng: DIRECTION = IMPORT.
 * Bước "Lập biên bản" của các flow nhập (lt-dau-thau, ...).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_HEADER")
// Cấu trúc mới 2026-09-16: BUSINESS_MINUTES đã bỏ. Biên bản nay là DOC_HEADER
// (phần chung) + 1 bảng DOC_BM_* chọn theo DOC_TYPE_CODE. Entity giữ nguyên tên
// getter/setter nên tầng service không phải sửa theo.
@AllArgsConstructor
@NoArgsConstructor
public class DocHeader {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_HEADER")
    @SequenceGenerator(sequenceName = "SEQ_DOC_HEADER", name = "SEQ_DOC_HEADER", allocationSize = 1)
    @Column(name = "DOC_HEADER_ID")
    private Long docHeaderId;

    /** IMPORT | EXPORT | NONE */
    @Column(name = "DIRECTION", length = 20, nullable = false)
    private String direction;

    /** Số hiệu biên bản */
    @Column(name = "DOC_NO", length = 50, nullable = false)
    private String docNo;


    @Column(name = "APPROVED_DATE")
    private LocalDate approvedDate;

    @Column(name = "PLAN_YEAR")
    private Integer planYear;


    /** Hình thức gửi duyệt: INTERNAL (trong hệ thống, ký số) | EXTERNAL (bên ngoài) */
    @Column(name = "SIGN_SUBMIT_MODE", length = 20)
    private String signSubmitMode;

    /** Số văn bản phê duyệt bên ngoài — chỉ khi SIGN_SUBMIT_MODE = EXTERNAL */
    @Column(name = "EXT_APPROVAL_NO", length = 50)
    private String extApprovalNo;

    /** Ngày phê duyệt bên ngoài — chỉ khi SIGN_SUBMIT_MODE = EXTERNAL */
    @Column(name = "EXT_APPROVAL_DATE")
    private LocalDate extApprovalDate;

    /** Mã hồ sơ bên hệ thống thứ 3 (QLVB) trả về khi gửi ký — chỉ khi SIGN_SUBMIT_MODE = EXT_SYSTEM (12/10). */
    @Column(name = "EXT_SEND_REF", length = 100)
    private String extSendRef;

    /** Thời điểm gửi sang hệ thống thứ 3 ký (lần gửi cuối). */
    @Column(name = "EXT_SENT_AT")
    private LocalDateTime extSentAt;

    /**
     * Mã {@code ITG_ENDPOINT} đã gọi để điền dữ liệu cho chứng từ này.
     * Khác null = một phần số liệu trên chứng từ đến từ hệ thống ngoài. Đi cùng {@link #extFetchedAt}.
     * Thêm 2026-09-22 theo {@code config-field/thiet-ke-database.md} §6.1.
     */
    @Column(name = "EXT_SOURCE_REF", length = 200)
    private String extSourceRef;

    /**
     * Thời điểm gọi API lấy dữ liệu. Chứng từ pháp lý phải giữ số liệu <b>lúc lập</b>, nên khi
     * {@code DOC_TYPE_LOOKUP.ON_EDIT_MODE = KEEP_SNAPSHOT} thì mở lại chứng từ là đọc từ DB,
     * KHÔNG gọi lại API — cột này là bằng chứng số liệu chụp lúc nào.
     */
    @Column(name = "EXT_FETCHED_AT")
    private LocalDate extFetchedAt;



    /** Số công văn/tờ trình */
    @Column(name = "DISPATCH_NO", length = 50)
    private String dispatchNo;





    /** Hình thức: dau-thau | truc-tiep | khac */
    @Column(name = "METHOD", length = 30)
    private String method;

    /**
     * Số lệnh nhập/xuất kho nguồn. <b>Đổi từ {@code orderId} 2026-09-16</b> —
     * bảng họ không còn cột khoá ngoại; liên kết thật ở {@code DOC_CROSS_REF}.
     */
    @Column(name = "ORDER_NO", length = 50)
    private String orderNo;


    /** Hàng hóa */


    @Column(name = "CONTRACT_NO", length = 50)
    private String contractNo;

    @Column(name = "CONTRACT_SIGN_DATE")
    private LocalDate contractSignDate;




    /**
     * Ngày lập chứng từ (cột đầu phiếu). Khoá {@code DOC_DATE} của form lưu ở DOC_ATTR (STORAGE=ATTR) — khi lưu
     * {@code DocHeaderAttrSync#mirrorAttrsToColumns} chép sang cột này để các màn đọc cột không thấy trống.
     */
    @Column(name = "DOC_DATE")
    private LocalDate docDate;

    @Column(name = "START_DATE")
    private LocalDate startDate;

    @Column(name = "END_DATE")
    private LocalDate endDate;

    @Column(name = "DEADLINE_DATE")
    private LocalDate deadlineDate;

    @Column(name = "STORAGE_DURATION")
    private Integer storageDuration;

    @Column(name = "ABSTRACT", length = 1000)
    private String abstractText;

    @Lob
    @Column(name = "NOTE")
    private String note;

    @Lob
    @Column(name = "CONCLUSION")
    private String conclusion;

    /** Trạng thái duyệt (DuThao/ChoDuyet/DaDuyet/TuChoi...) */
    @Column(name = "APPROVAL_STATUS", length = 30)
    private String approvalStatus;

    /** Lý do hủy — bắt buộc khi Hủy văn bản (Đã duyệt → Đã hủy). Thêm 05/10. */
    @Column(name = "CANCEL_REASON", length = 1000)
    private String cancelReason;

    /** Người hủy (cùng kiểu CREATED_BY). */
    @Column(name = "CANCELLED_BY", length = 100)
    private String cancelledBy;

    /** Thời điểm hủy. */
    @Column(name = "CANCELLED_AT")
    private LocalDateTime cancelledAt;

    /** Thời điểm Kết thúc nhập/xuất hàng của nhánh quyết định — đặt cùng lúc EXECUTION_STATUS=COMPLETED; null = chưa kết thúc. */
    @Column(name = "COMPLETED_AT")
    private LocalDateTime completedAt;

    /** Thời điểm bị Từ chối gần nhất — nguồn cột Ngày xử lý khi trạng thái Từ chối (quy-uoc-ql-nk.md). Thêm 29/10. */
    @Column(name = "REJECTED_AT")
    private LocalDateTime rejectedAt;

    /** Người từ chối gần nhất (cùng kiểu CREATED_BY). Thêm 29/10. */
    @Column(name = "REJECTED_BY", length = 100)
    private String rejectedBy;

    /**
     * Mã nhánh Chi cục của chứng từ nhập - khoá liên kết chứng từ ↔ nhánh, lưu riêng (BA vòng 8 Q3, vòng 9 Q1).
     * Thay văn bản mở nhánh không đổi mã. NULL = chứng từ xuất / chưa gắn nhánh. Thêm 29/10 (logic gán: phase D).
     */
    @Column(name = "BRANCH_KEY", length = 100)
    private String branchKey;


    /** Loại biên bản */
    @Column(name = "DOC_TYPE_CODE", length = 30)
    private String docTypeCode;


    // ==== Cột bổ sung 2026-09-09: 3 cột còn thiếu so với DDL (§6). ====








    /** Đơn vị lập chứng từ -> SYNC_ORG_UNIT.ORG_UNIT_ID. Thay cột ORG_UNIT (tên) 2026-09-22:
     *  lưu tên thì đơn vị đổi tên là chứng từ cũ hiện tên mới, và không join lên cây tổ chức được. */
    @Column(name = "ORG_UNIT_ID")
    private Long orgUnitId;

    /** Khoá quy trình Flowable của chứng từ. */
    @Column(name = "PROCESS_KEY", length = 255)
    private String processKey;

    /** Instance quy trình Flowable đang chạy. */
    @Column(name = "PROCESS_INSTANCE_ID", length = 64)
    private String processInstanceId;

    /**
     * Khoá object hiện hành trên kho lưu trữ (MinIO/Ceph) — file đã ký mới nhất. Từ lúc
     * {@code submitInternal} đóng băng bản trình tới khi ký xong từng bước, cột này được
     * {@code ApprovalEngine} cập nhật; phiếu EXTERNAL/không cấu hình mẫu in thì null.
     */
    @Column(name = "CURRENT_FILE_KEY", length = 500)
    private String currentFileKey;

    /**
     * Loại kiểm tra của biên bản/phiếu chất lượng — mã số AP_DOMAIN, TYPE theo SOURCE_REF của biểu mẫu
     * ({@code INSPECTION_KIND_LT} / {@code INSPECTION_KIND_VT}). Form động gửi trong {@code attrs}, ghi
     * vào cột này qua {@code DocWorkflowSupport#applyHeaderAttrs}. NULL với chứng từ không thuộc QLCL.
     */
    @Column(name = "INSPECTION_KIND", length = 30)
    private String inspectionKind;

    /** Số kế hoạch nguồn — bản sao SỐ, liên kết thật ở DOC_CROSS_REF. */
    @Column(name = "PLAN_NO", length = 50)
    private String planNo;

    /** Số quyết định nguồn — bản sao SỐ, liên kết thật ở DOC_CROSS_REF. */
    @Column(name = "DECISION_NO", length = 50)
    private String decisionNo;

    /** Số phiếu kho nguồn — bản sao SỐ, liên kết thật ở DOC_CROSS_REF. */
    @Column(name = "VOUCHER_NO", length = 50)
    private String voucherNo;

    /** Hiệu lực bản ghi: 1 = còn, 0 = đã ẩn (CK_DOC_HEADER_1). */
    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
























    /** Thời gian kiểm tra - đến ngày. */

}
