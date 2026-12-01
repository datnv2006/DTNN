package com.business.common.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.PaginationUtils;
import com.fis.common.util.ValidationUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.messaging.core.MessagePublisher;
import com.fis.messaging.core.MessagingClientRegistry;
import com.fis.security.util.SecurityUtils;
import com.business.common.entity.SystemEventNotify;
import com.business.common.model.mapper.NotificationMapper;
import com.business.common.model.request.NotificationFilter;
import com.business.common.model.request.NotifyRequest;
import com.business.common.model.request.TestSendNotificationRequest;
import com.business.common.model.response.NotificationResponse;
import com.business.common.repository.SystemEventNotifyRepository;
import com.business.common.service.NotificationService;
import com.business.common.specification.NotificationSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * @author Phuc Vu Minh
 * @since 30/09/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {
    static final String DEFAULT_KAFKA_TOPIC = "dtnn.notify.outbound-event";
    static final long SEND_TIMEOUT_SECONDS = 5;

    private final SystemEventNotifyRepository repo;
    private final NotificationSpecification specification;
    private final NotificationMapper mapper;
    private final MessagePublisher publisher;
    private final MessagingClientRegistry registry;

    /** Topic nhận sự kiện thông báo; notify-service là consumer duy nhất. */
    @Value("${notification.outbound.kafka-topic:" + DEFAULT_KAFKA_TOPIC + "}")
    private String kafkaTopic = DEFAULT_KAFKA_TOPIC;

    /** Tên connection Kafka ({@code messaging.kafka.<tên>}); trống = connection mặc định. */
    @Value("${notification.outbound.kafka-connection:}")
    private String kafkaConnection = "";

    @Override
    public void send(NotifyRequest req) {
        validate(req);

        if (req.getSentAt() == null) {
            req.setSentAt(LocalDateTime.now(ZoneId.systemDefault()));
        }

        publishToKafka(req);
    }

    // region Internals

    private void validate(NotifyRequest req) {
        if (!StringUtils.hasText(req.getEventCode())) {
            throw new IllegalArgumentException("eventCode is required");
        }
        if (CollectionUtils.isEmpty(req.getRecipients())) {
            throw new IllegalArgumentException("recipients is required");
        }
    }

    /**
     * Luôn phát lên Kafka (không còn điều kiện {@code rabbitRoutingKey} — trước đây thiếu khoá đó thì REST trả 204
     * mà không có gì được phát). Key = {@code correlationId}, thiếu thì {@code eventCode}; value = JSON
     * {@link NotifyRequest}.
     *
     * <p>CHỜ broker xác nhận (tối đa {@value #SEND_TIMEOUT_SECONDS}s) để API báo lỗi 503 thay vì 204 khi không phát
     * được — vì thế dùng thẳng {@code KafkaTemplate} của connection thay vì {@link MessagePublisher} (không trả future).
     */
    private void publishToKafka(NotifyRequest req) {
        String key = StringUtils.hasText(req.getCorrelationId()) ? req.getCorrelationId() : req.getEventCode();
        try {
            KafkaTemplate<String, Object> template = StringUtils.hasText(kafkaConnection)
                    ? registry.kafka(kafkaConnection) : registry.kafka();
            template.send(kafkaTopic, key, req).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable(key, e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            throw unavailable(key, e);
        }
        log.info("Published NotifyRequest to Kafka (topic='{}', key='{}', eventCode='{}')",
                kafkaTopic, key, req.getEventCode());
    }

    private ResponseStatusException unavailable(String key, Exception e) {
        log.error("Không phát được thông báo lên Kafka (topic='{}', key='{}'): {}", kafkaTopic, key, e.toString());
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Không gửi được thông báo, thử lại sau");
    }

    // endregion


    @Override
    @Transactional(readOnly = true)
    public PageableResponse<NotificationResponse> findAll(SearchRequest<NotificationFilter> request) {
        int page = request.getPagination() != null ? request.getPagination().getPage() : 0;
        int size = request.getPagination() != null ? request.getPagination().getSize() : 20;
        Sort sort;
        if (ValidationUtils.isNullOrEmpty(request.getSorts())) {
            sort = Sort.by(Sort.Direction.DESC, "sentAt");
        } else {
            sort = JpaOrderUtils.buildSort(request.getSorts());
        }
        if (ValidationUtils.isNullOrEmpty(request.getFilter().getRecipientId())) {
            request.getFilter().setRecipientId(SecurityUtils.getClaim("empId", String.class));
        }
        PageRequest pr = PageRequest.of(page, size, sort);
        Page<SystemEventNotify> p = repo.findAll(specification.findAll(request.getFilter()), pr);
        return PageableResponse.<NotificationResponse>builder()
                .content(mapper.toResponses(p.getContent()))
                .pageNumber(PaginationUtils.getPageNumber(request.getPagination()))
                .pageSize(p.getSize())
                .numberOfElements(p.getNumberOfElements())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .build();
    }

    @Override
    public Long getUnreadCount(NotificationFilter request) {
        if (ValidationUtils.isNullOrEmpty(request.getRecipientId())) {
            request.setRecipientId(SecurityUtils.getClaim("empId", String.class));
        }
        return repo.countUnread(request.getChannelId(),
                request.getRecipientType(),
                request.getRecipientId());
    }

    @Override
    @Transactional
    public void markAsRead(Long id) {
        SystemEventNotify n = repo.findById(id).orElseThrow();
        n.setReadAt(LocalDateTime.now(ZoneId.systemDefault()));
        n.setStatus("read");
        repo.save(n);
    }

    @Override
    @Transactional
    public void sendTestNotification(TestSendNotificationRequest request) {
        SystemEventNotify n = SystemEventNotify.builder()
                .eventCode("TEST")
                .channelId(0L)
                .title(request.getTitle())
                .body(request.getBody())
                .payload(request.getPayload() == null ? null : request.getPayload().toString())
                .recipientType("emp")
                .recipientId(0L)
                .recipient(request.getUsername())
                .status("sent")
                .scheduleAt(LocalDateTime.now(ZoneId.systemDefault()))
                .sentAt(LocalDateTime.now(ZoneId.systemDefault()))
                .createdDate(LocalDateTime.now(ZoneId.systemDefault()))
                .createdUser("system")
                .build();
        n = repo.save(n);

        // Tạo message object để publish
        Map<String, Object> message = new java.util.HashMap<>();
        message.put("id", n.getId());
        message.put("title", n.getTitle());
        message.put("body", n.getBody());
        message.put("sendTime", n.getSentAt() != null ? n.getSentAt().toString() : null);
        if (request.getPayload() != null) {
            message.put("payload", request.getPayload());
        }

        // Luồng thử RIÊNG (payload không phải NotifyRequest, exchange không có consumer) — chưa chuyển Kafka.
        // Sử dụng MessagePublisher với exchange rỗng (default exchange) và routing key
        String routingKey = "bca-notification." + request.getUsername();
        publisher.publishToRabbit("bca-noti-exchange", routingKey, message, null);
        log.info("Published test notification to Rabbit (rk='{}', id={})", routingKey, n.getId());
    }
}
