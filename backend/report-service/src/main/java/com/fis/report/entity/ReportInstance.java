package com.fis.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Một <b>bản</b> báo cáo đã lập từ một định nghĩa trong {@code REPORT_CONFIG}.
 *
 * <p>Phân biệt cho rõ: {@code REPORT_CONFIG} là <i>định nghĩa</i> (biểu mẫu 005.H trông thế nào, lấy
 * dữ liệu từ đâu); {@code REPORT_INSTANCE} là <i>một lần lập</i> (đơn vị nào, kỳ nào, ai lập, đang ở
 * bước ký nào). Cùng một biểu mẫu có nhiều bản: khác đơn vị, khác kỳ, hoặc lập lại sau khi bị từ chối.
 * Chuỗi ký số gắn vào bản, không gắn vào định nghĩa.</p>
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_INSTANCE")
public class ReportInstance {

    @Id
    @Column(name = "REPORT_INSTANCE_ID")
    @SequenceGenerator(name = "SEQ_REPORT_INSTANCE", sequenceName = "SEQ_REPORT_INSTANCE", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_INSTANCE")
    private Long reportInstanceId;

    @Column(name = "REPORT_CONFIG_ID", nullable = false)
    private Long reportConfigId;

    /**
     * Mã bản báo cáo, sinh lúc <b>Gửi duyệt</b> theo {@code REPORT_CONFIG.CODE_PATTERN}.
     * NULL khi còn nháp — Oracle cho phép nhiều NULL trong ràng buộc UNIQUE nên không mâu thuẫn.
     */
    @Column(name = "REPORT_CODE", length = 255)
    private String reportCode;

    @Column(name = "CODE_SEQ")
    private Integer codeSeq;

    @Column(name = "ORG_ID")
    private Long orgId;

    @Column(name = "ORG_NAME", length = 255)
    private String orgName;

    @Lob
    @Column(name = "PARAM_JSON")
    private String paramJson;

    @Column(name = "PERIOD_TYPE", length = 30)
    private String periodType;

    @Column(name = "TIME")
    private LocalDate time;

    @Column(name = "APPROVAL_STATUS", length = 30)
    private String approvalStatus;

    @Column(name = "PROCESS_INSTANCE_ID", length = 64)
    private String processInstanceId;

    /** Bản chưa ký (v0). Còn nháp thì sinh lại thoải mái. */
    @Column(name = "UNSIGNED_FILE_KEY", length = 500)
    private String unsignedFileKey;

    /**
     * Bản hiện hành. <b>Lưu khoá ĐẦY ĐỦ</b> do {@code ReportFileStorage.put} trả về — {@code fis-file}
     * ghép {@code base-path} lúc ghi nhưng không ghép lúc đọc, lưu khoá tự dựng là đọc lại 404.
     */
    @Column(name = "CURRENT_FILE_KEY", length = 500)
    private String currentFileKey;

    /** Kiểu ký chốt lúc Gửi duyệt; cả chuỗi ký của bản này dùng chung một kiểu. */
    @Column(name = "SIGN_MODE", length = 10)
    private String signMode;

    @Column(name = "REJECT_REASON", length = 1500)
    private String rejectReason;

    @Column(name = "CREATED_USER_NAME", length = 150)
    private String createdUserName;

    @Column(name = "APPROVED_USER_NAME", length = 150)
    private String approvedUserName;

    @Column(name = "APPROVED_AT")
    private LocalDateTime approvedAt;

    /** Lý do hủy (bắt buộc khi APPROVAL_STATUS -> CANCELLED). Thêm 12/10 */
    @Column(name = "CANCEL_REASON", length = 1500)
    private String cancelReason;

    /** Người hủy. Thêm 12/10 */
    @Column(name = "CANCELLED_BY", length = 100)
    private String cancelledBy;

    /** Thời điểm hủy. Thêm 12/10 */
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
