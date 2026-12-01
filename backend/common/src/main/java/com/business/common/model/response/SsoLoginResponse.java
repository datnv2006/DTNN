package com.business.common.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Kết quả của GET /auth/sso/login — URL để FE điều hướng cả trang sang Keycloak.
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SsoLoginResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private String redirectUrl;
}
