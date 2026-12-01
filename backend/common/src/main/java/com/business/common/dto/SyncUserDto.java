package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dữ liệu người dùng đồng bộ ({@code SYNC_USER}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncUserDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String username;
    private String keycloakId;
    private String fullName;
    private String employeeCode;
    private Long warehouseId;
    private String email;
    private String phone;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}