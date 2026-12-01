package com.fis.messaging.model.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Request to push a server-sent event to a specific username.
 *
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
@Data
public class SsePushRequest {
    
    /**
     * Target username to receive the event.
     */
    @NotBlank
    private String username;
    
    /**
     * Arbitrary payload sent to the client.
     */
    private Object data;
}
