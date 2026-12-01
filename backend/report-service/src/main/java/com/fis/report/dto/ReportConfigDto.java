package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportConfigDto {

    private Long reportConfigId;
    private Long reportGroupId;
    private Long reportConnectionId;
    private String code;
    private String name;
    private String description;
    private Integer exportOnline;
    private Integer exportOffline;
    private Integer viewExport;
    private Integer exportPdf;
    private Integer exportExcel;
    private Integer exportXls;
    private Integer exportDoc;
    private Integer exportCsv;
    /** Key BPMN của chuỗi duyệt; null = báo cáo không có luồng duyệt. */
    private String flowableProcessKey;

    /** Mẫu sinh mã bản báo cáo, vd {@code 005.H{yyyy}{MM}-{NN}}. */
    private String codePattern;

    /** Phạm vi đánh số {@code {NN}}: GLOBAL / ORG / ORG_PERIOD. */
    private String codeSeqScope;
    /** Cấp đơn vị thấp nhất được lập (AP_DOMAIN WAREHOUSE_LEVEL) — xem {@code ReportConfig#lowestOrgLevel}. */
    private String lowestOrgLevel;
    /** 1 = chặn Lập báo cáo trùng — xem {@code ReportConfig#checkDuplicate}. */
    private Integer checkDuplicate;

    private String scriptValidate;
    private String labelWidth;
    /** Cho phép service nghiệp vụ khác gọi qua API (E-W) — 1 = cho phép. */
    private Integer apiCallable;
    /** Xuất dạng dữ liệu (stream từ query, bỏ qua render Jasper) cho Excel/CSV — 1 = bật. */
    private Integer dataExportMode;
    /** Nội dung JRXML (chỉ trả ở API chi tiết, rỗng ở danh sách). */
    private String designTemplate;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
