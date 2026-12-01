package com.fis.report.model.request;

import lombok.Data;

import java.time.LocalDate;
import java.util.Map;

/** Bộ lọc lưới "danh sách bản báo cáo đã lập" của một định nghĩa báo cáo. */
@Data
public class ReportInstanceFilterRequest {

    /** Một trong hai (reportConfigId hoặc reportConfigCode) dùng để lọc theo định nghĩa báo cáo. */
    private Long reportConfigId;
    private String reportConfigCode;

    private String reportCode;
    private Long orgId;
    private String periodType;
    private LocalDate time;
    private String approvalStatus;
    private Map<String, Object> params;
}
