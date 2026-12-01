package com.fis.integration.security;

import com.fis.integration.model.EndpointConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

/**
 * Bản mặc định khi ký số TẮT ({@code integration.signing.enabled=false}) — không thêm header nào.
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "integration.signing", name = "enabled", havingValue = "false", matchIfMissing = true)
public class NoOpMessageSigner implements MessageSigner {

    @Override
    public Map<String, String> sign(String body, EndpointConfig cfg) {
        log.trace("Ký số TẮT — bỏ qua.");
        return Collections.emptyMap();
    }
}
