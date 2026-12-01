package com.fis.notify.listener;

import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import com.business.common.model.request.NotifyRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.messaging.constants.KafkaBeanNames;
import com.fis.notify.service.NotifySendService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Consumer của Kafka topic {@code dtnn.notify.outbound-event} (group {@code dtnn-notify}) — thay
 * {@link OutboundNotifyListener} (RabbitMQ) từ 2026-10-13.
 *
 * <p>Value nhận dạng {@code String} rồi tự parse thành {@link NotifyRequest}: bản tin là JSON thuần (không header
 * {@code __TypeId__}) nên hệ thống đối tác không phải Java vẫn publish được, và bản tin hỏng không làm vỡ
 * deserializer của container (kẹt partition).</p>
 *
 * <h2>Không bao giờ nghẽn partition, không retry vô hạn</h2>
 * <p>Mọi nhánh lỗi — JSON hỏng, thiếu {@code eventCode}/{@code recipients}, engine ném exception — đều đẩy
 * NGUYÊN payload sang DLQ kèm header lý do rồi coi như đã xử lý (offset được commit). Engine vốn không ném cho lỗi
 * nghiệp vụ (xem {@link NotifySendService#process}); exception ở đây là lỗi hạ tầng/lập trình. Phát lại từ DLQ có
 * thể gửi trùng nếu lượt đầu đã gửi được một số kênh trước khi lỗi.</p>
 *
 * <h2>Chỉ bật ở ĐÚNG notify-service</h2>
 * <p>{@code notification.listener.outbound.enabled=true} chỉ ở notify-service. Máy dev chạy local với cùng group
 * {@code dtnn-notify} trỏ vào Kafka DEV sẽ giành partition của bản đã deploy.</p>
 *
 * @since 2026-10-13
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notification.listener.outbound", name = "enabled", havingValue = "true")
public class OutboundNotifyKafkaListener {

    /** Phải khớp {@code messaging.kafka.<tên>} trong backend.yml. */
    public static final String CONNECTION = "notify";

    static final String LISTENER_CONTAINER_FACTORY =
            KafkaBeanNames.Prefix.STRING_LISTENER_CONTAINER_FACTORY + CONNECTION;

    private final NotifySendService sendService;
    private final ObjectMapper objectMapper;
    private final OutboundNotifyDeadLetterPublisher deadLetter;

    @KafkaListener(
            topics = "${notification.outbound.kafka-topic:dtnn.notify.outbound-event}",
            containerFactory = LISTENER_CONTAINER_FACTORY)
    public void onMessage(ConsumerRecord<String, String> consumerRecord) {
        String requestId = requestId(consumerRecord);
        MDC.put(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, requestId);
        MDC.put(RequestLoggingConstants.TRACE_ID, requestId);
        try {
            handle(consumerRecord);
        } catch (Throwable t) { // NOSONAR java:S1181 — cố ý bắt cả Error: Error bay ra khỏi listener làm spring-kafka DỪNG container
            // Không để bay lên: container sẽ retry rồi bỏ, còn DLQ mới giữ được bản tin.
            log.error("Lỗi không xử lý được bản tin thông báo (key={}): {}", consumerRecord.key(), t.getMessage(), t);
            deadLetter.publish(consumerRecord, "processing-error: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        } finally {
            MDC.remove(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
            MDC.remove(RequestLoggingConstants.TRACE_ID);
        }
    }

    /** correlationId của bản tin (nếu đọc được) để log + notify_send_log nhóm theo đúng sự kiện; không thì UUID. */
    private String requestId(ConsumerRecord<String, String> consumerRecord) {
        try {
            if (StringUtils.hasText(consumerRecord.value())) {
                String correlationId = objectMapper.readTree(consumerRecord.value()).path("correlationId").asText("");
                if (StringUtils.hasText(correlationId)) {
                    return correlationId;
                }
            }
        } catch (Exception ignored) {
            // payload hỏng: handle() sẽ đẩy DLQ, ở đây chỉ cần một id
        }
        return UUID.randomUUID().toString();
    }

    private void handle(ConsumerRecord<String, String> consumerRecord) {
        NotifyRequest request = parse(consumerRecord);
        if (request == null) {
            return;
        }
        if (!StringUtils.hasText(request.getEventCode())) {
            deadLetter.publish(consumerRecord, "missing-eventCode");
            return;
        }
        if (CollectionUtils.isEmpty(request.getRecipients())) {
            deadLetter.publish(consumerRecord, "missing-recipients");
            return;
        }
        log.info("Nhận sự kiện thông báo (Kafka): eventCode={}, kênh={}, {} người nhận, correlationId={}",
                request.getEventCode(), request.getChannelCodes(), request.getRecipients().size(),
                request.getCorrelationId());
        int written = sendService.process(request);
        log.info("Đã xử lý sự kiện {}: ghi {} dòng log gửi", request.getEventCode(), written);
    }

    /** @return request, hoặc {@code null} nếu payload hỏng (đã chuyển DLQ) */
    private NotifyRequest parse(ConsumerRecord<String, String> consumerRecord) {
        String payload = consumerRecord.value();
        if (!StringUtils.hasText(payload)) {
            deadLetter.publish(consumerRecord, "empty-payload");
            return null;
        }
        try {
            NotifyRequest request = objectMapper.readValue(payload, NotifyRequest.class);
            if (request == null) { // payload "null"
                deadLetter.publish(consumerRecord, "empty-payload");
            }
            return request;
        } catch (Exception e) {
            deadLetter.publish(consumerRecord, "malformed-json: " + e.getMessage());
            return null;
        }
    }
}
