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
public class ReportTemplateDto {

    private Long reportTemplateId;
    private Long reportConfigId;
    private String name;
    private String scriptApply;
    /** Nội dung JRXML (rỗng ở danh sách, có ở API tải template). */
    private String designTemplate;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
