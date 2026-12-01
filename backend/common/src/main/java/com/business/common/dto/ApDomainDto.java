package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * @author system
 * @since 2025-01-30
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ApDomainDto {

    private Long id;
    private String type;
    private String code;
    private String name;
    private String value;
    private String description;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
