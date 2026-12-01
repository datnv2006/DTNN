package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin người dùng lấy trực tiếp từ Keycloak. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KeycloakUserDto {

    private String id;
    private String username;
    /** Họ tên — in trên chứng từ, ghi về {@code SYNC_USER.FULL_NAME}. */
    private String fullName;
    private String email;
    private Boolean enabled;
    private Long positionId;
    private String positionName;
    private Long orgUnitId;
    private String orgUnitName;
}
