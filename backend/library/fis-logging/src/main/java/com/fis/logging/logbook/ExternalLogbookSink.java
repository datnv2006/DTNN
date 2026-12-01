package com.fis.logging.logbook;

import com.fis.common.util.ValidationUtils;
import com.fis.core.constants.CoreConstants;
import com.fis.core.constants.CoreHttpHeader;
import com.fis.core.util.CoreUtils;
import com.fis.core.util.NetworkUtils;
import com.fis.logging.config.properties.LoggingProperties;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.runtime.ModuleIdentityProvider;
import com.fis.logging.spi.LogEventBus;
import com.fis.logging.util.HeaderUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Scheduler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.zalando.logbook.*;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * A Logbook Sink that asynchronously delivers exchanges to DB or a broker.
 *
 * @author Phuc Vu Minh
 * @since 04/09/2025
 */
@Slf4j
public final class ExternalLogbookSink implements Sink {
    
    private final LoggingProperties properties;
    private final ModuleIdentityProvider moduleIdentityProvider;
    private final LogEventBus logEventBus;
    private final MultipartBodySummarizer multipartBodySummarizer;
    
    /**
     * In-flight cache: stores the partial event created at request phase until response arrives.
     */
    private final Cache<@lombok.NonNull String, LogEvent> inflight;
    
    public ExternalLogbookSink(LoggingProperties properties,
                               ModuleIdentityProvider moduleIdentityProvider,
                               LogEventBus logEventBus,
                               MultipartBodySummarizer multipartBodySummarizer) {
        this.properties = properties;
        this.moduleIdentityProvider = moduleIdentityProvider;
        this.logEventBus = logEventBus;
        this.multipartBodySummarizer = multipartBodySummarizer;
        
        // Build cache
        this.inflight = buildInflightCacheBuilder().build();
    }
    
    @Override
    public void write(@NonNull Precorrelation precorrelation, @NonNull HttpRequest request) {
        LogEvent.Origin origin = resolveOrigin(request);
        LogEvent event = LogEvent.builder()
                .requestId(resolveRequestId(request))
                .correlationId(precorrelation.getId())
                .origin(origin)
                .appName(moduleIdentityProvider.getAppName())
                .hostName(moduleIdentityProvider.getHostName())
                .hostIp(moduleIdentityProvider.getHostIp())
                .username(resolveUsername())
                .tenantId(CoreUtils.getTenantId())
                .startedAt(resolveStartTime(origin, precorrelation))
                .remoteAddr(resolveClientIp(request))
                .method(request.getMethod())
                .scheme(request.getScheme())
                .host(request.getHost())
                .port(request.getPort().orElse(null))
                .path(request.getPath())
                .query(request.getQuery())
                .targetService(resolveTargetService(request, origin))
                .requestHeaders(getHeadeMap(request))
                .requestBody(getRequestBody(request, origin))
                .build();
        
        inflight.put(precorrelation.getId(), event);
        
        if (properties.getBus().isPublishRequestPhase()) {
            logEventBus.publish(buildLogMessage(precorrelation, HttpLogMessage.Phase.REQUEST, event));
        }
    }
    
    @Override
    public void write(@NonNull Correlation correlation, @NonNull HttpRequest request, @NonNull HttpResponse response) {
        final LogEvent event = getAndRemove(correlation.getId());
        if (event == null) {
            log.debug("Inflight log event not found for correlationId={}", correlation.getId());
            return;
        }
        
        event.setEndedAt(resolveEndTime(correlation));
        event.setDurationMs(resolveDurationMs(event));
        event.setStatus(response.getStatus());
        event.setResponseHeaders(getHeadeMap(response));
        event.setResponseBody(getResponseBody(response));
        
        logEventBus.publish(buildLogMessage(correlation, HttpLogMessage.Phase.RESPONSE, event));
    }
    
    // region Internal Helpers
    
    private HttpLogMessage buildLogMessage(Precorrelation precorrelation, HttpLogMessage.Phase phase, LogEvent logEvent) {
        return HttpLogMessage.builder()
                .correlationId(precorrelation.getId())
                .phase(phase)
                .payload(logEvent)
                .build();
    }
    
    private LogEvent getAndRemove(String key) {
        return inflight.asMap().remove(key);
    }
    
    private String resolveClientIp(HttpRequest request) {
        return NetworkUtils.resolveClientIp(new LogbookIpContext(request), true);
    }
    
    private String resolveUsername() {
        String username = CoreUtils.getUsername();
        return !ValidationUtils.isNullOrEmpty(username) ? username : CoreConstants.User.SYSTEM;
    }
    
    private Instant resolveStartTime(LogEvent.Origin origin, Precorrelation precorrelation) {
        if (origin == LogEvent.Origin.SERVER) {
            Instant startTime = CoreUtils.getRequestStartTime();
            if (startTime != null) {
                return startTime;
            }
        }
        Instant startTime = precorrelation.getStart();
        return startTime == null ? Instant.now() : startTime;
    }
    
    private Instant resolveEndTime(Correlation correlation) {
        Instant endTime = correlation.getEnd();
        return endTime == null ? Instant.now() : endTime;
    }
    
    private long resolveDurationMs(LogEvent event) {
        Instant startAt = event.getStartedAt();
        Instant endAt = event.getEndedAt();
        return Duration.between(startAt, endAt).toMillis();
    }
    
    private String resolveRequestId(HttpRequest request) {
        String requestId = CoreUtils.getRequestId();
        if (requestId == null) {
            requestId = request.getHeaders().getFirst(CoreHttpHeader.REQUEST_ID);
        }
        return requestId;
    }
    
    private LogEvent.Origin resolveOrigin(HttpRequest request) {
        return request.getOrigin() == Origin.LOCAL ? LogEvent.Origin.CLIENT : LogEvent.Origin.SERVER;
    }
    
    private String resolveTargetService(HttpRequest request, LogEvent.Origin origin) {
        if (origin == LogEvent.Origin.CLIENT) {
            return request.getHeaders().getFirst(CoreHttpHeader.TARGET_SERVICE);
        }
        return null;
    }
    
    private Map<String, String> getHeadeMap(HttpMessage message) {
        return HeaderUtils.toJoinedValueMap(message);
    }
    
    /**
     * Lượt gọi vào dạng multipart: Logbook chỉ cho chữ {@code <multipart>} ⇒ dựng lại trường text +
     * thông tin file. Xem {@link MultipartBodySummarizer}.
     */
    private String getRequestBody(HttpRequest request, LogEvent.Origin origin) {
        if (multipartBodySummarizer != null && origin == LogEvent.Origin.SERVER) {
            String summary = multipartBodySummarizer.summarize(request);
            if (summary != null) {
                return extractBody(() -> summary);
            }
        }
        return extractBody(() -> safeBody(request));
    }
    
    public String getResponseBody(HttpResponse response) {
        return extractBody(() -> safeBody(response));
    }
    
    private String extractBody(BodySupplier supplier) {
        if (!properties.getHttp().isStoreBodies()) {
            return null;
        }
        try {
            String body = supplier.get();
            return truncateBody(body, properties.getHttp().getMaxBodyChars());
        } catch (IOException ex) {
            return null;
        }
    }
    
    private String truncateBody(String body, int maxChars) {
        if (body == null) {
            return null;
        }
        if (maxChars > 0 && body.length() > maxChars) {
            return body.substring(0, maxChars) + "...(truncated)";
        }
        return body;
    }
    
    private String safeBody(HttpRequest request) {
        try {
            return request.getBodyAsString();
        } catch (Exception e) {
            return null;
        }
    }
    
    private static String safeBody(HttpResponse response) {
        try {
            return response.getBodyAsString();
        } catch (Exception e) {
            return null;
        }
    }
    
    private Caffeine<@lombok.NonNull Object, @lombok.NonNull Object> buildInflightCacheBuilder() {
        Duration ttl = properties.getHttp().getInflightTtl() != null ? properties.getHttp().getInflightTtl() : Duration.ofMinutes(5);
        long maxSize = properties.getHttp().getInflightMaxSize();
        
        // Build cache
        Caffeine<@lombok.NonNull Object, @lombok.NonNull Object> builder = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .scheduler(Scheduler.systemScheduler()); // Real-time evict
        
        if (maxSize > 0) {
            builder.maximumSize(maxSize);
        }
        
        return builder;
    }
    
    @FunctionalInterface
    private interface BodySupplier {
        String get() throws IOException;
    }
    
    // endregion
}
