package com.fis.logging.config;

import com.fis.logging.logbook.SensitiveDataMasking;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.zalando.logbook.BodyFilter;
import org.zalando.logbook.HeaderFilter;
import org.zalando.logbook.QueryFilter;
import org.zalando.logbook.autoconfigure.LogbookProperties;

/**
 * Cong tac {@code fis.logging.mask-sensitive.enabled} (mac dinh true, service noi vao env {@code LOG_MASK_SENSITIVE}).
 * Xem {@link SensitiveDataMasking}: PIN luon che, con credential che theo cong tac nay.
 */
@Configuration
public class LogbookMaskingConfig {

    @Bean
    public HeaderFilter sensitiveHeaderFilter(LogbookProperties props,
            @Value("${fis.logging.mask-sensitive.enabled:true}") boolean enabled) {
        return SensitiveDataMasking.headerFilter(props, enabled);
    }

    @Bean
    public QueryFilter sensitiveQueryFilter(LogbookProperties props,
            @Value("${fis.logging.mask-sensitive.enabled:true}") boolean enabled) {
        return SensitiveDataMasking.queryFilter(props, enabled);
    }

    @Bean
    public BodyFilter sensitiveBodyFilter(@Value("${fis.logging.mask-sensitive.enabled:true}") boolean enabled) {
        return SensitiveDataMasking.bodyFilter(enabled);
    }
}
