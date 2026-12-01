package com.fis.notification.model.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * @author Phuc Vu Minh
 * @since 16/12/2025
 */
@Data
public class OAuthTokenResponse {
    
    @JsonProperty("token_type")
    private String tokenType;
    
    @JsonProperty("expires_in")
    private long expiresIn;
    
    @JsonProperty("access_token")
    private String accessToken;
}
