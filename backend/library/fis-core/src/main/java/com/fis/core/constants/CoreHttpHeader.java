package com.fis.core.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CoreHttpHeader {
    
    public static final String LANGUAGE = "Accept-Language";
    public static final String TENANT_ID = "X-Tenant-Id";
    public static final String REQUEST_ID = "X-Request-Id";
    public static final String TARGET_SERVICE = "X-Target-Service";
}
