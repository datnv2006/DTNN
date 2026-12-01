package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-08-04
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DataPermissionAssignmentFilterRequest {

    private String keyword;      // Search theo rule name
    private String entityName;   // Filter theo entity
    private String subjectType;  // Filter theo GLOBAL / USER / GROUP
    private String subjectId;    // Filter theo subject ID (UUID user / group id)
    private Long ruleId;         // Filter theo specific rule
    private Integer status;      // Filter theo status (0/1)
}
