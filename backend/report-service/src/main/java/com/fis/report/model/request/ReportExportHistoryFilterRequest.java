package com.fis.report.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportExportHistoryFilterRequest {
    private String reportCode;
    private String reportName;
    private String note;
    private Integer status;
    private Long reportConfigId;
}
