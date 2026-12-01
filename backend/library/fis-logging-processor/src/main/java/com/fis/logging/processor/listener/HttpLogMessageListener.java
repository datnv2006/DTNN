package com.fis.logging.processor.listener;

import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.processor.sink.HttpLogSink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;

/**
 * Spring event listener that receives {@link HttpLogMessage}
 * instances from the application context and dispatches them
 * to all registered {@link HttpLogSink} implementations.
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "logging.processor", name = "enabled", havingValue = "true", matchIfMissing = true)
public class HttpLogMessageListener {
    
    private final List<HttpLogSink> sinks;
    
    /**
     * Handle inbound HTTP log messages and dispatch to sinks.
     *
     * @param message HTTP log event emitted by SpringLogEventBus
     */
    @EventListener
    public void onHttpLogMessage(HttpLogMessage message) {
        if (CollectionUtils.isEmpty(sinks)) {
            if (log.isDebugEnabled()) {
                log.debug("No HttpLogSink beans registered, dropping log event {}", message.getCorrelationId());
            }
            return;
        }
        
        for (HttpLogSink sink : sinks) {
            try {
                sink.handle(message);
            } catch (Exception ex) {
                log.warn("HttpLogSink {} failed for correlationId={}: {}",
                        sink.getClass().getSimpleName(),
                        message.getCorrelationId(),
                        ex.getMessage());
            }
        }
    }
}
