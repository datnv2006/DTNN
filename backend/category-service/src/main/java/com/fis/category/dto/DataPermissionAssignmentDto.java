package com.fis.category.dto;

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
public class DataPermissionAssignmentDto {

    private Long id;
    /** GLOBAL | GROUP | USER. */
    private String subjectType;
    private String subjectId;
    private String entityName;
    private Long ruleId;
    private Integer priority;
    private Integer status;

    /** Read-only, service set tay để hiển thị (không map từ entity). */
    private String ruleCode;
    /** Read-only, service set tay để hiển thị. */
    private String ruleName;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
