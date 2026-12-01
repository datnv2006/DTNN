package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * @author system
 * @since 2026-08-04
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DataPermissionRuleDto {

    private Long id;
    /** Tên BẢNG nghiệp vụ áp dụng (UPPERCASE). */
    private String entityName;
    private String ruleCode;
    private String ruleName;
    private String description;
    /** Chuỗi JSON cây điều kiện WHERE. */
    private String ruleJson;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
