package com.fis.logging.bus;

import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.spi.LogEventBus;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded, loss-tolerant in-process event bus.
 *
 * <p>Design:
 * <ul>
 *   <li>Bounded {@link ArrayBlockingQueue} to prevent memory bloat.</li>
 *   <li>Single consumer drain loop scheduled on the provided {@link Executor}.</li>
 *   <li>Backpressure: {@code offer()}; silently drop when full.</li>
 *   <li>Graceful shutdown via a poison pill.</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Slf4j
public final class SpringLogEventBus implements LogEventBus {
    
    private static final HttpLogMessage POISON = HttpLogMessage.builder().correlationId("__STOP__").build();
    
    private final ApplicationEventPublisher publisher;
    private final Executor executor;
    private final int capacity;
    
    private ArrayBlockingQueue<HttpLogMessage> queue;
    private final AtomicBoolean consumerStarted = new AtomicBoolean(false);
    private volatile boolean running = true;
    
    public SpringLogEventBus(ApplicationEventPublisher publisher,
                             Executor executor,
                             int capacity) {
        this.publisher = publisher;
        this.executor = executor;
        this.capacity = capacity;
        init();
    }
    
    /**
     * Initialize the bounded queue and schedule a single consumer.
     */
    public void init() {
        int cap = Math.max(100, capacity);
        this.queue = new ArrayBlockingQueue<>(cap);
        if (consumerStarted.compareAndSet(false, true)) {
            executor.execute(this::drainLoop);
        }
    }
    
    /**
     * Signal the consumer and wake it up using a poison pill.
     */
    @PreDestroy
    public void stop() {
        running = false;
        boolean injected = queue.offer(POISON);
        if (!injected && log.isDebugEnabled()) {
            log.debug("Queue full on stop; consumer will exit on next take()");
        }
    }
    
    @Override
    public void publish(HttpLogMessage message) {
        if (!running || message == null) {
            return;
        }
        boolean offered = queue.offer(message); // Non-blocking
        if (!offered && log.isDebugEnabled()) {
            log.debug("Log bus queue full, dropping event: {}", safeId(message));
        }
    }
    
    // region Internals
    
    /**
     * Main consumer loop (blocking on queue.take; no busy-wait).
     */
    private void drainLoop() {
        try {
            for (; ; ) {
                HttpLogMessage m = queue.take(); // Blocking
                if (m == POISON || !running) {
                    break;
                }
                safelyPublish(m);
            }
        } catch (InterruptedException ie) {
            log.error("Interrupted while waiting for publish event: {}", ie.getMessage(), ie);
            Thread.currentThread().interrupt();
        }
    }
    
    private void safelyPublish(HttpLogMessage m) {
        try {
            publisher.publishEvent(m);
        } catch (Exception ex) {
            // Never terminate the loop due to listener errors
            log.warn("Publish event failed {}: {}", safeId(m), ex.toString());
        }
    }
    
    private String safeId(HttpLogMessage m) {
        return m == null ? "na" : Objects.toString(m.getCorrelationId(), "na");
    }
    
    // endregion
}
