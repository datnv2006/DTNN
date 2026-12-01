package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dữ liệu quyết định đồng bộ ({@code SYNC_DECISION}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncDecisionDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long decisionId;
    private String decisionType;
    private String decisionNo;
    private LocalDateTime issueDate;
    private Long issueOrgUnitId;
    private String issueOrgName;
    private String summary;
    private String issuerLevel;
    private LocalDateTime execFromDate;
    private LocalDateTime execToDate;
    private LocalDateTime syncedAt;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}