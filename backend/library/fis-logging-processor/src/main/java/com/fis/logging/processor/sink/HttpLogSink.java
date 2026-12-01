package com.fis.logging.processor.sink;

import com.fis.logging.model.HttpLogMessage;

/**
 * Contract for all HTTP log sinks.
 *
 * <p>Implementations must be non-blocking or delegate heavy work
 * to asynchronous infrastructure in order not to slow down the
 * main application flow.</p>
 *
 * @author Phuc Vu Minh
 * @since 16/11/2025
 */
public interface HttpLogSink {
    
    /**
     * Handle a single HTTP log message.
     *
     * @param message HTTP log message to process, never {@code null}.
     */
    void handle(HttpLogMessage message);
}
