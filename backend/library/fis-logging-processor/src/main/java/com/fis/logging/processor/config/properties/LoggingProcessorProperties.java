package com.fis.logging.processor.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "logging.processor")
public class LoggingProcessorProperties {
    
    /**
     * Master switch to enable the processor (listener + sinks).
     * Default: true.
     */
    private boolean enabled = true;

    private Db db = new Db();

    private Kafka kafka = new Kafka();

    private Api api = new Api();

    private Retention retention = new Retention();

    /**
     * Thời hạn lưu log — MongoDB tự xoá bằng index TTL (xem
     * {@code com.fis.logging.processor.config.LogRetentionConfig}).
     *
     * <p><b>Chỉ có tác dụng ở service consumer</b> (service đang ghi Mongo).
     *
     * <p>Con số mặc định chọn theo mục đích dùng, không phải chọn bừa:
     * <ul>
     *   <li>{@code http-exchange-log} <b>30 ngày</b> — dùng để điều tra sự cố và đối soát với bên
     *       thứ 3. Quá 1 tháng thì gần như không ai tra tới, mà đây là collection nặng nhất
     *       (444k document / 168MB kể cả index, tăng ~27k/ngày — đo DEV 2026-09-09) và chứa cả
     *       {@code Authorization} lẫn body nghiệp vụ, giữ lâu là tăng rủi ro chứ không tăng giá trị.</li>
     *   <li>{@code access-log} <b>90 ngày</b> — vết truy cập, nhẹ (95k document / 3.2MB) và hay bị
     *       hỏi lại "ai vào màn này hồi tháng trước", nên giữ lâu hơn.</li>
     * </ul>
     *
     * <p>⚠️ Đổi con số ở đây là ĐỦ: lần khởi động sau lớp cấu hình sẽ {@code collMod} index về
     * thời hạn mới. KHÔNG cần xoá index tay.
     */
    @Data
    public static class Retention {
        /**
         * Default <b>true</b> — khác hầu hết cờ khác trong file này.
         *
         * <p>Cố ý: mặc định TẮT nghĩa là ai quên bật thì collection tăng vô hạn mà không có gì
         * báo, đúng tình trạng đã tồn tại tới 2026-09-09. Mặc định BẬT thì trường hợp xấu nhất là
         * mất log cũ hơn thời hạn — thấy ngay và sửa được bằng một dòng cấu hình.
         */
        private boolean enabled = true;

        /** Thời hạn lưu {@code http_exchange_log}. */
        private Duration httpExchangeLog = Duration.ofDays(30);

        /** Thời hạn lưu {@code access_log}. */
        private Duration accessLog = Duration.ofDays(90);
    }

    /**
     * API tra log (HttpExchangeLogController). Chỉ bật ở service đang GHI collection
     * {@code http_exchange_log} (category-service).
     *
     * <p>⚠️ Log chứa header (có Authorization) và body — route phải được siết ở gateway, chỉ mở cho
     * nhóm quản trị. KHÔNG dựa vào tầng service để chặn (4 service nghiệp vụ đặt
     * {@code require-authentication: false}).
     */
    @Data
    public static class Api {
        /** Default false — không tự mở cửa đọc log ở mọi service. */
        private boolean enabled = false;
    }

    /**
     * Đẩy log HTTP qua Kafka thay vì mỗi service tự ghi Mongo (cùng cơ chế với audit log:
     * producer chỉ publish, một consumer duy nhất ghi DB).
     *
     * <p>Vì sao: trước 2026-08-11 mỗi service tự ghi Mongo (cờ {@code db.enabled}, đã gỡ) — 5 app
     * cùng mở connection Mongo và cùng ghi {@code http_client_exchange_log} /
     * {@code http_server_exchange_log}. Qua Kafka thì producer chỉ tốn 1 lần publish, đổi cụm log
     * tập trung hoặc thêm consumer (ELK, cảnh báo) không phải sửa service nghiệp vụ.
     *
     * <p>Vai trò từng service (khớp cách audit log phân vai — {@code category-service} là consumer):
     * <table>
     *   <tr><th>Vai trò</th><th>{@code kafka.enabled}</th><th>{@code kafka.consumer.enabled}</th></tr>
     *   <tr><td>producer (import/export/quality/admin)</td><td>true</td><td>false</td></tr>
     *   <tr><td>consumer (category-service)</td><td>true</td><td><b>true</b></td></tr>
     * </table>
     *
     * <p>Consumer cũng bật {@code kafka.enabled=true} — log của chính nó cũng đi qua Kafka rồi tự
     * consume lại, y như {@code category-service} vừa phát vừa nhận audit event. KHÔNG còn đường ghi
     * Mongo trực tiếp nào để mà ghi trùng: {@code HttpLogMongoWriter} không nằm trong chuỗi
     * {@code HttpLogSink}, và {@code _id} của document là {@code correlationId} nên giao lại bản tin
     * chỉ ghi đè.
     *
     * <p>⚠️ {@code kafka.consumer.enabled} chỉ bật ở <b>một</b> service. Bật nhiều nơi thì Kafka chia
     * partition, mỗi app ghi một phần.
     */
    @Data
    public static class Kafka {
        /**
         * Bật sink publish log HTTP lên Kafka — đường ra DUY NHẤT của log HTTP.
         * Tắt ở service nào thì log HTTP của service đó không đi đâu cả (không có đường ghi
         * Mongo trực tiếp nữa). Default: false.
         */
        private boolean enabled = false;

        /**
         * Tên connection trong {@code messaging.kafka.<name>}. Tách riêng khỏi connection
         * {@code audit} để sau này chuyển HTTP log sang cụm Kafka khác mà không đụng audit.
         */
        private String connection = "httplog";

        /**
         * Topic nhận log HTTP.
         */
        private String topic = "dtnn.log.http-exchange";

        /**
         * Publish lỗi thì ghi JSON sự kiện vào logger {@code http-log-fallback} để nạp lại tay.
         *
         * <p>Default <b>false</b> — khác audit (audit bật vì mất vết audit là mất bằng chứng).
         * Log HTTP mất 1 dòng không nghiêm trọng, mà payload có cả body nên ghi ra file dễ phình.
         */
        private boolean fallbackFileEnabled = false;

        private Consumer consumer = new Consumer();

        @Data
        public static class Consumer {
            /**
             * Bật {@code @KafkaListener} nhận log HTTP rồi ghi Mongo, và bật luôn
             * {@code HttpLogMongoWriter}. CHỈ bật ở 1 service ({@code category-service}, cùng
             * service nhận audit event) — bật nhiều nơi thì mỗi app ghi một phần theo partition.
             */
            private boolean enabled = false;
        }
    }

    @Data
    public static class Db {
        // GỠ 2026-08-11: cờ `enabled` cũ dùng để bật đường ghi Mongo TRỰC TIẾP từ chuỗi
        // HttpLogSink. Đã xoá hẳn tính năng đó — log HTTP nay chỉ đi qua Kafka (giống audit log),
        // và HttpLogMongoWriter bật theo `logging.processor.kafka.consumer.enabled`.
        // Các cờ còn lại dưới đây là tham số của chính bộ ghi (batch/executor), vẫn dùng.

        /**
         * Use batch writes.
         * Accumulates events and flushes by size or interval.
         * Default: false.
         */
        private boolean batchEnabled = false;
        
        /**
         * Max events per batch before immediate flush.
         * Used only when batch is enabled.
         * Default: 100.
         */
        private int batchSize = 100;
        
        /**
         * Maximum number of log events kept in the in-memory batch queue.
         * Default: 10_000.
         */
        private int batchQueueCapacity = 10_000;
        
        /**
         * Max time to buffer events before forced flush.
         * Ignored if null/≤0.
         * Used only when batch is enabled.
         * Default: 5s.
         */
        private Duration batchFlushInterval = Duration.ofSeconds(5);
        
        /**
         * Executor configuration for asynchronous DB writes.
         *
         * <p>Controls the dedicated thread pool that persists log events to the database.
         * When disabled, you can wire your own {@link java.util.concurrent.Executor}
         * instead of using the auto-configured one.</p>
         */
        private DbExecutor executor = new DbExecutor();
        
        @Data
        public static class DbExecutor {
            /**
             * Master switch for the dedicated logging DB executor.
             *
             * <p>When set to {@code false}, the auto-configuration for the
             * logging DB executor bean is skipped and you are expected to
             * provide your own Executor bean.</p>
             *
             * Default: true.
             */
            private boolean enabled = true;
            
            /**
             * Core pool size of the DB executor.
             *
             * <p>This is the minimum number of threads kept alive to process
             * log write tasks.</p>
             *
             * Default: 2.
             */
            private int corePoolSize = 2;
            
            /**
             * Maximum pool size of the DB executor.
             *
             * <p>Upper bound of threads used for bursts of log write tasks.</p>
             *
             * Default: 4.
             */
            private int maxPoolSize = 4;
            
            /**
             * Queue capacity for pending DB write tasks.
             *
             * <p>When the queue is full and all threads are busy, the configured
             * {@link java.util.concurrent.RejectedExecutionHandler} policy is applied.</p>
             *
             * Default: 1_000.
             */
            private int queueCapacity = 1_000;
            
            /**
             * Idle time before excess threads are terminated.
             *
             * <p>Applies to threads above {@link #corePoolSize}.</p>
             *
             * Default: 30s.
             */
            private Duration keepAlive = Duration.ofSeconds(30);
            
            /**
             * Thread name prefix for the logging DB executor.
             *
             * <p>Useful for debugging and monitoring thread dumps.</p>
             *
             * Default: {@code "logging-db-"}.
             */
            private String threadNamePrefix = "logging-db-";
        }
    }
}
