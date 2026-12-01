package com.fis.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import lombok.Setter;

/**
 * Định nghĩa báo cáo (metadata + template JRXML). Bảng REPORT_CONFIG của bộ tham khảo.
 * DESIGN_TEMPLATE là CLOB chứa nội dung .jrxml.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_CONFIG")
public class ReportConfig {

    @Id
    @Column(name = "REPORT_CONFIG_ID")
    @SequenceGenerator(name = "SEQ_REPORT_CONFIG", sequenceName = "SEQ_REPORT_CONFIG", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_CONFIG")
    private Long reportConfigId;

    /** Nhóm báo cáo (REPORT_GROUP.REPORT_GROUP_ID). */
    @Column(name = "REPORT_GROUP_ID")
    private Long reportGroupId;

    /** Kết nối CSDL nguồn (REPORT_CONNECTION.REPORT_CONNECTION_ID). */
    @Column(name = "REPORT_CONNECTION_ID")
    private Long reportConnectionId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "NAME", length = 250)
    private String name;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "EXPORT_ONLINE")
    private Integer exportOnline;

    @Column(name = "EXPORT_OFFLINE")
    private Integer exportOffline;

    @Column(name = "VIEW_EXPORT")
    private Integer viewExport;

    @Column(name = "EXPORT_PDF")
    private Integer exportPdf;

    @Column(name = "EXPORT_EXCEL")
    private Integer exportExcel;

    @Column(name = "EXPORT_XLS")
    private Integer exportXls;

    @Column(name = "EXPORT_DOC")
    private Integer exportDoc;

    @Column(name = "EXPORT_CSV")
    private Integer exportCsv;

    /** Key BPMN của chuỗi duyệt. NULL = báo cáo này không có luồng duyệt, chỉ xem/xuất. */
    @Column(name = "FLOWABLE_PROCESS_KEY", length = 255)
    private String flowableProcessKey;

    /** Mẫu sinh mã bản báo cáo, vd {@code 005.H{yyyy}{MM}-{NN}}. Xem {@code ReportCodeGenerator}. */
    @Column(name = "CODE_PATTERN", length = 100)
    private String codePattern;

    /** Phạm vi đánh số {@code {NN}}: GLOBAL / ORG / ORG_PERIOD. */
    @Column(name = "CODE_SEQ_SCOPE", length = 30)
    private String codeSeqScope;

    /**
     * Cấp đơn vị thấp nhất được lập (mã AP_DOMAIN {@code WAREHOUSE_LEVEL}, vd {@code BUILDING}): lập ở cấp này select
     * dữ liệu nghiệp vụ theo ngăn/lô ghi {@code REPORT_INSTANCE_ATTR}; cấp trên lấy dòng ngăn/lô từ bản Đã duyệt của cấp
     * dưới. Truyền vào mẫu qua tham số dựng sẵn {@code FIS_LOWEST_LEVEL}. NULL = báo cáo không lưu theo cấp.
     */
    @Column(name = "LOWEST_ORG_LEVEL", length = 20)
    private String lowestOrgLevel;

    /**
     * 1 = chặn Lập báo cáo trùng: đã có bản cùng {@code ORG_ID} + cùng giá trị các tham số của popup Lập (xem
     * {@code ReportInstanceDuplicateGuard}) ở trạng thái DRAFT/PENDING/APPROVED. NULL/0 = không kiểm.
     */
    @Column(name = "CHECK_DUPLICATE")
    private Integer checkDuplicate;

    @Column(name = "SCRIPT_VALIDATE", length = 4000)
    private String scriptValidate;

    /** Cho phép service nghiệp vụ khác gọi qua API (E-W). 1 = cho phép, 0/null = không. */
    @Column(name = "API_CALLABLE")
    private Integer apiCallable;

    /**
     * Xuất dạng DỮ LIỆU (stream thẳng từ query → bảng phẳng, bỏ qua render Jasper) cho Excel/CSV.
     * 1 = bật (RAM ~hằng số, hợp báo cáo khối lượng lớn, mất layout JRXML); 0/null = render qua Jasper.
     */
    @Column(name = "DATA_EXPORT_MODE")
    private Integer dataExportMode;

    /** Object key của JRXML trên storage (MinIO/S3/ổ đĩa) — thay cho CLOB để portable + nhẹ DB. */
    @Column(name = "TEMPLATE_OBJECT_KEY", length = 500)
    private String templateObjectKey;

    @Column(name = "LABEL_WIDTH", length = 50)
    private String labelWidth;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100, updatable = false)
    private String createdBy;

    @Column(name = "CREATED_AT", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
