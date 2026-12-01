package com.fis.category.model.request;

import lombok.Data;

/** Dữ liệu tạo/cập nhật tài khoản Keycloak. */
@Data
public class KeycloakUserRequest {

    private String id;
    private String username;
    private String password;
    /** Họ tên (bắt buộc, tối đa 255 ký tự). */
    private String fullName;
    private String email;
    private Long positionId;
    private Long orgUnitId;
}
