package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportApiDto {

    private Long reportApiId;
    private String code;
    private String name;
    private String description;
    private Integer status;
    /** 1 = JSON, 2 = SQL, 3 = REST, 4 = Oracle procedure trả SYS_REFCURSOR. */
    private Integer type;
    private String contents;
    private Long reportConnectionId;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /** Danh sách mã tham số tự trích (chỉ trả ở API chi tiết). */
    private List<String> paramCodes;
}
