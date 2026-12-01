package com.business.common.model.request;

import lombok.Data;

/**
 * Body của {@code POST /auth/refresh-token}.
 *
 * @author system
 */
@Data
public class SsoRefreshRequest {

    private String refreshToken;
}
