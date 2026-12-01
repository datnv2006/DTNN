package com.fis.logging.spi;

import com.fis.logging.model.HttpLogMessage;

/**
 * In-process bus for broadcasting HTTP log messages.
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
public interface LogEventBus {
    
    /**
     * Publish an event to the bus. Must be non-blocking.
     *
     * @param message event to publish (ignored if null)
     */
    void publish(HttpLogMessage message);
}
