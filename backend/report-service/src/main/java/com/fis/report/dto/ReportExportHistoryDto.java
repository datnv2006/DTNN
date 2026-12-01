package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Bản ghi lịch sử/hàng đợi xuất báo cáo (không kèm params CLOB ở danh sách). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportExportHistoryDto {
    private Long reportExportHistoryId;
    private Long reportConfigId;
    private String reportCode;
    private String reportName;
    private String docType;
    private String note;
    private Integer status;
    private String objectKey;
    private String fileName;
    private Long fileSize;
    private String errorMessage;
    private String userName;
    private LocalDateTime requestedDatetime;
    private LocalDateTime finishedDatetime;
}
