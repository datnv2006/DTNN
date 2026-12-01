package com.fis.logging.config;

import com.fis.logging.config.properties.LogbookExtraProperties;
import com.fis.logging.config.properties.LoggingProperties;
import com.fis.logging.logbook.CustomHttpLogWriter;
import com.fis.logging.logbook.ExternalLogbookSink;
import com.fis.logging.logbook.FailSafeSink;
import com.fis.logging.logbook.MultipartBodySummarizer;
import com.fis.logging.runtime.ModuleIdentityProvider;
import com.fis.logging.spi.LogEventBus;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.zalando.logbook.HttpLogFormatter;
import org.zalando.logbook.HttpLogWriter;
import org.zalando.logbook.Logbook;
import org.zalando.logbook.Sink;
import org.zalando.logbook.autoconfigure.LogbookProperties;
import org.zalando.logbook.core.ChunkingSink;
import org.zalando.logbook.core.CompositeSink;
import org.zalando.logbook.core.DefaultSink;
import org.zalando.logbook.spring.LogbookClientHttpRequestInterceptor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Configuration
@RequiredArgsConstructor
public class LogbookConfig {
    
    private final LogbookProperties logbookProperties;
    private final LogbookExtraProperties logbookExtraProperties;
    private final LoggingProperties loggingProperties;
    
    private final ModuleIdentityProvider moduleIdentityProvider;
    
    private final ObjectProvider<LogEventBus> logEventBusProvider;
    
    @Bean
    public HttpLogWriter httpLogWriter() {
        return new CustomHttpLogWriter(logbookExtraProperties);
    }
    
    @Bean
    public Sink compositeSink(HttpLogFormatter formatter, HttpLogWriter writer) {
        List<Sink> delegates = new ArrayList<>();
        
        // Console Sink (DefaultSink) + Optional ChunkingSink
        Sink console = new DefaultSink(formatter, writer);
        int chunkSize = logbookProperties.getWrite().getChunkSize();
        if (chunkSize > 0) {
            console = new ChunkingSink(console, chunkSize);
        }
        delegates.add(console);
        
        // External Sink (DB or Broker)
        if (loggingProperties.getHttp().isCaptureEnabled()) {
            Sink external = new ExternalLogbookSink(loggingProperties, moduleIdentityProvider,
                    logEventBusProvider.getIfAvailable(), multipartBodySummarizer());
            delegates.add(external);
        }

        // Bọc fail-safe: Logbook gọi sink ĐỒNG BỘ ngay trong filter (inbound) và trong
        // LogbookClientHttpRequestInterceptor (outbound) -> sink ném exception là request
        // nghiệp vụ chết theo. Đặc biệt nguy hiểm ở đường gọi bên thứ 3: văn bản có thể
        // đã gửi đi rồi mà phía mình báo lỗi. Xem FailSafeSink.
        return new FailSafeSink(new CompositeSink(delegates));
    }

    /**
     * Che trường text của multipart theo CÙNG danh sách {@code logbook.obfuscate}: tham số
     * ({@code parameters}), khoá JSON ({@code json-body-fields}) và 3 trường form Logbook mặc định
     * luôn che ({@code client_secret}, {@code password}, {@code refresh_token} — {@code BodyFilters}).
     */
    private MultipartBodySummarizer multipartBodySummarizer() {
        LogbookProperties.Obfuscate obfuscate = logbookProperties.getObfuscate();
        Set<String> masked = new HashSet<>(Set.of("client_secret", "password", "refresh_token"));
        masked.addAll(obfuscate.getParameters());
        masked.addAll(obfuscate.getJsonBodyFields());
        return new MultipartBodySummarizer(masked, obfuscate.getReplacement());
    }

    /**
     * Interceptor ghi log cho MỌI lời gọi HTTP đi ra (outbound), gồm cả
     * {@code fis-integration} khi gọi API bên thứ 3.
     *
     * <p>Logbook autoconfigure KHÔNG cấp bean này — nó chỉ có sẵn cấu hình cho Apache
     * HttpClient và Feign, không có cho {@code RestClient}/{@code RestTemplate} của Spring.
     * Thiếu bean thì nhánh {@code Origin.CLIENT} của {@link ExternalLogbookSink} không bao
     * giờ chạy và collection {@code http_client_exchange_log} luôn rỗng.
     *
     * <p>Bean này <b>chưa có tác dụng</b> cho tới khi được khai trong
     * {@code rest.client.interceptors} — {@code RestClientConfig} của {@code fis-core} chỉ
     * nạp interceptor theo danh sách FQCN trong cấu hình (tra bean trước, mới fallback
     * {@code new}). Nhờ vậy bật/tắt được theo từng service mà không sửa code.
     *
     * <p>Yêu cầu {@code rest.client.buffering-enabled=true} (mặc định đã true) để body
     * đọc được nhiều lần.
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(LogbookClientHttpRequestInterceptor.class)
    public LogbookClientHttpRequestInterceptor logbookClientHttpRequestInterceptor(Logbook logbook) {
        return new LogbookClientHttpRequestInterceptor(logbook);
    }
}
