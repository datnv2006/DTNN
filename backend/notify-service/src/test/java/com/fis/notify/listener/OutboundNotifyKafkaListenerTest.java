package com.fis.notify.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import com.business.common.model.request.NotifyRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.messaging.core.MessagingClientRegistry;
import com.fis.notify.service.NotifySendService;

class OutboundNotifyKafkaListenerTest {

    private static final String TOPIC = "dtnn.notify.outbound-event";
    private static final String VALID = """
            {"eventCode":"E_TEST","channelCodes":["WEB"],"recipients":["u1"],"recipientType":"USERNAME",
             "variables":{"name":"A"},"correlationId":"C-1","sentAt":"2026-10-13T10:15:30"}""";

    private final NotifySendService sendService = mock(NotifySendService.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> template = mock(KafkaTemplate.class);
    private final MessagingClientRegistry registry = mock(MessagingClientRegistry.class);
    private OutboundNotifyKafkaListener listener;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(registry.kafka("notifydlq")).thenReturn(template);
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));
        listener = new OutboundNotifyKafkaListener(sendService, new ObjectMapper().findAndRegisterModules(),
                new OutboundNotifyDeadLetterPublisher(registry));
    }

    private static ConsumerRecord<String, String> inboundRecord(String value) {
        return new ConsumerRecord<>(TOPIC, 2, 41L, "C-1", value);
    }

    @SuppressWarnings("unchecked")
    private ProducerRecord<String, Object> dlqRecord() {
        ArgumentCaptor<ProducerRecord<String, Object>> c = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(c.capture());
        return c.getValue();
    }

    private static String header(ProducerRecord<String, Object> r, String name) {
        return new String(r.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    private void assertDeadLettered(String original, String reasonPrefix) {
        ProducerRecord<String, Object> r = dlqRecord();
        assertThat(r.topic()).isEqualTo("dtnn.notify.outbound-event.dlq");
        assertThat(r.key()).isEqualTo("C-1");
        assertThat(r.value()).isEqualTo(original);
        assertThat(header(r, "x-error-reason")).startsWith(reasonPrefix);
        assertThat(header(r, "x-original-topic")).isEqualTo(TOPIC);
        assertThat(header(r, "x-original-partition")).isEqualTo("2");
        assertThat(header(r, "x-original-offset")).isEqualTo("41");
        assertThat(header(r, "x-failed-at")).isNotBlank();
    }

    @Test
    @DisplayName("Bản tin hợp lệ -> parse NotifyRequest, gọi engine, không vào DLQ")
    void happy_path() {
        when(sendService.process(any())).thenReturn(1);

        listener.onMessage(inboundRecord(VALID));

        ArgumentCaptor<NotifyRequest> c = ArgumentCaptor.forClass(NotifyRequest.class);
        verify(sendService).process(c.capture());
        assertThat(c.getValue().getEventCode()).isEqualTo("E_TEST");
        assertThat(c.getValue().getRecipients()).containsExactly("u1");
        assertThat(c.getValue().getChannelCodes()).containsExactly("WEB");
        assertThat(c.getValue().getVariables()).containsEntry("name", "A");
        assertThat(c.getValue().getCorrelationId()).isEqualTo("C-1");
        assertThat(c.getValue().getSentAt()).isNotNull();
        verify(template, never()).send(any(ProducerRecord.class));
    }

    @Test
    @DisplayName("JSON hỏng -> DLQ giữ nguyên chuỗi gốc + header, engine không được gọi")
    void json_hong() {
        listener.onMessage(inboundRecord("{not json"));

        verify(sendService, never()).process(any());
        assertDeadLettered("{not json", "malformed-json");
    }

    @Test
    @DisplayName("Payload rỗng -> DLQ")
    void payload_rong() {
        listener.onMessage(inboundRecord("  "));

        verify(sendService, never()).process(any());
        assertDeadLettered("  ", "empty-payload");
    }

    @Test
    @DisplayName("Thiếu eventCode -> DLQ")
    void thieu_event_code() {
        String json = "{\"recipients\":[\"u1\"]}";

        listener.onMessage(inboundRecord(json));

        verify(sendService, never()).process(any());
        assertDeadLettered(json, "missing-eventCode");
    }

    @Test
    @DisplayName("Thiếu recipients -> DLQ")
    void thieu_recipients() {
        String json = "{\"eventCode\":\"E\",\"recipients\":[]}";

        listener.onMessage(inboundRecord(json));

        verify(sendService, never()).process(any());
        assertDeadLettered(json, "missing-recipients");
    }

    @Test
    @DisplayName("Engine ném exception -> DLQ, listener không ném (không nghẽn partition)")
    void engine_nem_exception() {
        when(sendService.process(any())).thenThrow(new IllegalStateException("mongo down"));

        listener.onMessage(inboundRecord(VALID));

        assertDeadLettered(VALID, "processing-error: IllegalStateException: mongo down");
    }

    @Test
    @DisplayName("DLQ cũng lỗi -> listener vẫn không ném")
    void dlq_loi_van_khong_nem() {
        CompletableFuture<Object> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("kafka down"));
        when(template.send(any(ProducerRecord.class))).thenAnswer(i -> failed);

        listener.onMessage(inboundRecord("{not json"));

        verify(sendService, never()).process(any());
        verify(template).send(any(ProducerRecord.class));
    }

    @Test
    @DisplayName("MDC requestId = correlationId của bản tin khi engine chạy")
    void mdc_theo_correlation_id() {
        String[] seen = new String[1];
        when(sendService.process(any())).thenAnswer(i -> {
            seen[0] = org.slf4j.MDC.get(com.fis.core.constants.RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
            return 1;
        });

        listener.onMessage(inboundRecord(VALID));

        assertThat(seen[0]).isEqualTo("C-1");
        assertThat(org.slf4j.MDC.get(com.fis.core.constants.RequestLoggingConstants.REQUEST_ID_ATTRIBUTE)).isNull();
    }
}
