package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dữ liệu địa bàn ({@code SYNC_AREA}) qua API đồng bộ.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncAreaDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long areaId;
    private String code;
    private String name;
    private Long parentId;
    private String areaLevel;
    private Integer sortOrder;
    private LocalDateTime syncedAt;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
