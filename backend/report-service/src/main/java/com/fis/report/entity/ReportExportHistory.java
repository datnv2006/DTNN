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

import java.time.LocalDateTime;

/**
 * Lịch sử/hàng đợi xuất báo cáo offline. Bảng REPORT_EXPORT_HISTORY.
 * STATUS: 0 = chờ xử lý, 1 = đang xử lý, 2 = hoàn tất, 3 = lỗi.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_EXPORT_HISTORY")
public class ReportExportHistory {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_PROCESSING = 1;
    public static final int STATUS_DONE = 2;
    public static final int STATUS_ERROR = 3;

    @Id
    @Column(name = "REPORT_EXPORT_HISTORY_ID")
    @SequenceGenerator(name = "SEQ_REPORT_EXPORT_HISTORY", sequenceName = "SEQ_REPORT_EXPORT_HISTORY", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_EXPORT_HISTORY")
    private Long reportExportHistoryId;

    @Column(name = "REPORT_CONFIG_ID")
    private Long reportConfigId;

    @Column(name = "REPORT_CODE", length = 50)
    private String reportCode;

    @Column(name = "REPORT_NAME", length = 250)
    private String reportName;

    /** pdf/xlsx/xls/docx/csv. */
    @Column(name = "DOC_TYPE", length = 10)
    private String docType;

    /** Ghi chú người dùng nhập khi xuất offline (để phân biệt file trong lịch sử). */
    @Column(name = "NOTE", length = 500)
    private String note;

    /** JSON giá trị tham số lúc yêu cầu. */
    @Lob
    @Column(name = "PARAMS")
    private String params;

    @Column(name = "STATUS")
    private Integer status;

    /** Object key trên storage (MinIO/local) khi hoàn tất. */
    @Column(name = "OBJECT_KEY", length = 500)
    private String objectKey;

    @Column(name = "FILE_NAME", length = 250)
    private String fileName;

    @Column(name = "FILE_SIZE")
    private Long fileSize;

    @Column(name = "ERROR_MESSAGE", length = 2000)
    private String errorMessage;

    @Column(name = "USER_NAME", length = 100)
    private String userName;

    @Column(name = "REQUESTED_DATETIME")
    private LocalDateTime requestedDatetime;

    /** Thời điểm bắt đầu xử lý (set khi claim). */
    @Column(name = "PROCESSING_DATETIME")
    private LocalDateTime processingDatetime;

    /**
     * Hạn "thuê" job: node đang xử lý gia hạn định kỳ (heartbeat). Khi node còn sống, lease luôn ở tương lai;
     * node chết → lease hết hạn → job được reclaim về PENDING. An toàn với báo cáo render lâu (không đoán timeout).
     */
    @Column(name = "LEASE_UNTIL")
    private LocalDateTime leaseUntil;

    @Column(name = "FINISHED_DATETIME")
    private LocalDateTime finishedDatetime;
}
