package com.fis.logging.processor.writer;

import com.fis.core.constants.CoreBeanNames;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.processor.config.properties.LoggingProcessorProperties;
import com.fis.logging.processor.entity.HttpExchangeLog;
import com.fis.logging.processor.model.mapper.LogEventMapper;
import com.fis.logging.processor.service.HttpExchangeLogService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Ghi log HTTP xuống MongoDB. CHỈ được gọi từ {@code HttpLogKafkaListener} — tức chỉ ở service
 * consumer, sau khi bản tin đã đi qua Kafka.
 *
 * <p><b>CỐ Ý KHÔNG implement {@code HttpLogSink}</b> (trước 2026-08-11 lớp này tên
 * {@code DbHttpLogSink} và có implement). Lý do: {@code HttpLogMessageListener} duyệt MỌI bean
 * {@code HttpLogSink}, nên khi còn là sink thì bật đồng thời {@code db.enabled} và
 * {@code kafka.enabled} sẽ ghi Mongo HAI lần cho cùng một lượt gọi — một lần trực tiếp, một lần
 * nữa sau khi service tự consume lại bản tin mình vừa publish. Bỏ khỏi chuỗi sink thì cấu hình
 * sai KHÔNG thể dựng lại đường ghi trực tiếp được nữa.
 *
 * <p>Kiến trúc giống audit log: producer chỉ publish lên Kafka, không ai ghi DB trực tiếp; một
 * consumer duy nhất ghi. Xem {@code LoggingProcessorProperties.Kafka}.
 *
 * @author Phuc Vu Minh
 * @since 16/11/2025
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "logging.processor.kafka.consumer", name = "enabled", havingValue = "true")
public class HttpLogMongoWriter {
    
    private final HttpExchangeLogService exchangeLogService;
    private final LoggingProcessorProperties properties;
    private final LogEventMapper eventMapper;
    private final TaskScheduler taskScheduler;
    
    private final Executor executor;
    
    /**
     * Shared batch buffer for log events (both SERVER and CLIENT origins).
     *
     * <p>Events are accumulated here in batch mode. Flushing is triggered by
     * either reaching the configured batch size or by a periodic time-based task.</p>
     */
    private final BlockingQueue<LogEvent> batchQueue;
    
    public HttpLogMongoWriter(
            HttpExchangeLogService exchangeLogService,
            LoggingProcessorProperties properties,
            LogEventMapper eventMapper,
            TaskScheduler taskScheduler,
            @Qualifier("loggingDbExecutor") ObjectProvider<Executor> loggingDbExecutorProvider,
            @Qualifier(CoreBeanNames.APP_TASK_EXECUTOR) ObjectProvider<Executor> appTaskExecutorProvider
    ) {
        this.exchangeLogService = exchangeLogService;
        this.properties = properties;
        this.eventMapper = eventMapper;
        this.taskScheduler = taskScheduler;
        this.executor = resolveExecutor(loggingDbExecutorProvider, appTaskExecutorProvider);
        this.batchQueue = createBatchQueue(properties);
    }
    
    @PostConstruct
    public void init() {
        if (properties.getDb().isBatchEnabled()) {
            scheduleBatchFlush();
        }
    }
    
    /**
     * Shutdown hook to perform a best-effort flush of any remaining batch
     * events and stop the DB executor gracefully.
     */
    @PreDestroy
    public void shutdown() {
        flushBatchQueue();
    }
    
    /** Ghi 1 bản tin log HTTP xuống Mongo (gọi từ consumer Kafka). */
    public void write(HttpLogMessage message) {
        if (message == null || message.getPayload() == null) {
            return;
        }
        
        if (message.getPhase() == HttpLogMessage.Phase.REQUEST) {
            return;
        }
        
        handleResponsePhase(message.getPayload());
    }
    
    // region Internals
    
    /**
     * Handle a response-phase event.
     */
    private void handleResponsePhase(LogEvent event) {
        if (event == null) {
            return;
        }
        
        if (properties.getDb().isBatchEnabled()) {
            appendToBatch(event);
            return;
        }
        
        submitWrite(Collections.singletonList(event));
    }
    
    /**
     * Append a single event to the shared batch queue and trigger a flush
     * when the configured batch size is reached.
     */
    private void appendToBatch(LogEvent event) {
        if (event == null || event.getOrigin() == null) {
            return;
        }
        
        boolean offered = batchQueue.offer(event);
        if (!offered) {
            log.warn("HTTP log batch buffer is full, dropping event {}", event.getCorrelationId());
            return;
        }
        
        int batchSize = Math.max(1, properties.getDb().getBatchSize());
        if (batchQueue.size() >= batchSize) {
            flushBatchQueue();
        }
    }
    
    /**
     * Schedule periodic batch flush for partial buffers.
     *
     * <p>Time-based flushing is only active when:</p>
     * <ul>
     *   <li>{@code logging.processor.db.batch-enabled = true}, and</li>
     *   <li>{@code logging.processor.db.batch-flush-interval} is positive.</li>
     * </ul>
     */
    private void scheduleBatchFlush() {
        Duration interval = properties.getDb().getBatchFlushInterval();
        if (interval == null || interval.isZero() || interval.isNegative()) {
            return;
        }
        
        taskScheduler.scheduleAtFixedRate(this::flushBatchQueue, interval);
    }
    
    /**
     * Drain current batch queue and persist remaining events.
     */
    private void flushBatchQueue() {
        if (!properties.getDb().isBatchEnabled()) {
            return;
        }
        
        List<LogEvent> snapshot = new ArrayList<>();
        batchQueue.drainTo(snapshot, properties.getDb().getBatchSize());
        
        if (snapshot.isEmpty()) {
            return;
        }
        
        submitWrite(snapshot);
    }
    
    /**
     * Submit events for asynchronous DB write.
     */
    private void submitWrite(List<LogEvent> events) {
        if (CollectionUtils.isEmpty(events)) {
            return;
        }
        
        executor.execute(() -> writeEvents(events));
    }
    
    /**
     * Perform actual DB write, either in single-record mode or in batch mode.
     */
    private void writeEvents(List<LogEvent> events) {
        if (!properties.getDb().isBatchEnabled()) {
            for (LogEvent event : events) {
                writeSingle(event);
            }
            return;
        }
        
        writeInBatch(events);
    }
    
    /**
     * Persist a single log event.
     */
    private void writeSingle(LogEvent event) {
        if (event == null || event.getOrigin() == null) {
            return;
        }
        try {
            exchangeLogService.save(eventMapper.toEntity(event));
        } catch (Exception ex) {
            log.warn("Failed to persist HTTP log event {}: {}", event.getCorrelationId(), ex.getMessage());
        }
    }
    
    /**
     * Ghi theo lô. Từ 2026-08-11 chỉ còn MỘT lô: 2 chiều SERVER/CLIENT đã gộp về một collection,
     * phân biệt bằng {@code origin} — trước đây phải tách 2 lô, 2 service, 2 lần flush.
     */
    private void writeInBatch(List<LogEvent> events) {
        int batchSize = Math.max(1, properties.getDb().getBatchSize());
        List<HttpExchangeLog> batch = new ArrayList<>();

        for (LogEvent event : events) {
            if (event == null || event.getOrigin() == null) {
                continue;
            }

            batch.add(eventMapper.toEntity(event));

            if (batch.size() >= batchSize) {
                exchangeLogService.saveAll(batch);
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            exchangeLogService.saveAll(batch);
        }
    }

    private Executor resolveExecutor(ObjectProvider<Executor> loggingDbExecutorProvider,
                                     ObjectProvider<Executor> appTaskExecutorProvider) {
        Executor loggingExecutor = loggingDbExecutorProvider.getIfAvailable();
        if (loggingExecutor != null) {
            return loggingExecutor;
        }
        
        Executor appExecutor = appTaskExecutorProvider.getIfAvailable();
        if (appExecutor != null) {
            return appExecutor;
        }
        
        throw new IllegalStateException(
                "No Executor available for HttpLogMongoWriter. Provide 'loggingDbExecutor' or '" +
                        CoreBeanNames.APP_TASK_EXECUTOR + "'."
        );
    }
    
    private BlockingQueue<LogEvent> createBatchQueue(LoggingProcessorProperties props) {
        int capacity = Math.max(1, props.getDb().getBatchQueueCapacity());
        return new LinkedBlockingQueue<>(capacity);
    }
    
    // endregion
}
