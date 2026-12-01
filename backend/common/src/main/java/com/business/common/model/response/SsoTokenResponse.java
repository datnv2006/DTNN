package com.business.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Token trả cho FE sau khi đổi code hoặc refresh.
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SsoTokenResponse implements Serializable {
    /**
     * Serial version UID.
     */
    private static final long serialVersionUID = 1L;
    /**
     * Access token.
     */
    @JsonProperty("access_token")
    private String accessToken;

    /**
     * Thời gian hết hạn của access token.
     */
    @JsonProperty("expires_in")
    private Long expiresIn;

    /**
     * Refresh token.
     */
    @JsonProperty("refresh_token")
    private String refreshToken;

    /**
     * Thời gian hết hạn của refresh token.
     */
    @JsonProperty("refresh_expires_in")
    private Long refreshExpiresIn;

    /**
     * Loại token.
     */
    @JsonProperty("token_type")
    private String tokenType;

    /**
     * Trạng thái phiên.
     */
    @JsonProperty("session_state")
    private String sessionState;

    /**
     * Phạm vi.
     */
    @JsonProperty("scope")
    private String scope;

    /** Giữ field để tương thích Java API cũ; callback không còn điền field này. */
    @JsonProperty("user_info")
    private SsoUserInfoResponse userInfo;
}
