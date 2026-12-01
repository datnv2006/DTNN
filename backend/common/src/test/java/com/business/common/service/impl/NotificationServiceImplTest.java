package com.business.common.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.business.common.model.request.NotifyRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.messaging.core.MessagePublisher;
import com.fis.messaging.core.MessagingClientRegistry;

/** {@code send()} luôn phát lên Kafka; các khoá {@code rabbit*} cũ (đã bỏ khỏi {@link NotifyRequest}) bị bỏ qua. */
class NotificationServiceImplTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> template = mock(KafkaTemplate.class);
    private final MessagingClientRegistry registry = mock(MessagingClientRegistry.class);
    private final NotificationServiceImpl service =
            new NotificationServiceImpl(null, null, null, mock(MessagePublisher.class), registry);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(registry.kafka()).thenReturn(template);
        when(registry.kafka("notify")).thenReturn(template);
        when(template.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));
    }

    private static NotifyRequest.NotifyRequestBuilder request() {
        return NotifyRequest.builder().eventCode("E_TEST").recipients(List.of("u1"));
    }

    @Test
    @DisplayName("Không có rabbitRoutingKey vẫn phát Kafka (trước đây 204 mà không phát gì); key = correlationId")
    void phat_kafka_khong_can_routing_key() {
        NotifyRequest req = request().correlationId("C-1").build();

        service.send(req);

        verify(template).send("dtnn.notify.outbound-event", "C-1", req);
        assertThat(req.getSentAt()).isNotNull();
    }

    @Test
    @DisplayName("Thiếu correlationId -> key = eventCode")
    void key_roi_ve_event_code() {
        service.send(request().build());

        verify(template).send(eq("dtnn.notify.outbound-event"), eq("E_TEST"), any());
    }

    @Test
    @DisplayName("Bản tin client cũ còn khoá rabbit*: parse được, vẫn chỉ phát Kafka")
    void rabbit_bi_bo_qua() throws Exception {
        NotifyRequest req = new ObjectMapper().readValue("""
                {"eventCode":"E_TEST","recipients":["u1"],
                 "rabbitConnection":"main","rabbitExchange":"","rabbitRoutingKey":"outbound-notify-event"}
                """, NotifyRequest.class);

        service.send(req);

        verify(template).send(anyString(), anyString(), any());
        verify(registry, never()).rabbit();
        verify(registry, never()).rabbit(anyString());
    }

    @Test
    @DisplayName("Có kafka-connection + topic cấu hình -> dùng đúng connection/topic")
    void connection_va_topic_cau_hinh_duoc() {
        ReflectionTestUtils.setField(service, "kafkaTopic", "t.custom");
        ReflectionTestUtils.setField(service, "kafkaConnection", "notify");

        service.send(request().correlationId("C-2").build());

        verify(registry).kafka("notify");
        verify(template).send(eq("t.custom"), eq("C-2"), any());
    }

    @Test
    @DisplayName("Broker không xác nhận (lỗi) -> 503, không im lặng 204")
    void broker_loi_thi_503() {
        CompletableFuture<SendResult<String, Object>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("broker down"));
        when(template.send(anyString(), anyString(), any())).thenReturn(failed);

        assertThatThrownBy(() -> service.send(request().build()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("send() ném đồng bộ (vd hết max.block) -> 503")
    void send_nem_dong_bo_thi_503() {
        when(template.send(anyString(), anyString(), any())).thenThrow(new IllegalStateException("metadata timeout"));

        NotifyRequest req = request().build();

        assertThatThrownBy(() -> service.send(req)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("Thiếu eventCode / recipients -> IllegalArgumentException, không phát")
    void validate_thieu_truong() {
        NotifyRequest thieuEventCode = NotifyRequest.builder().recipients(List.of("u")).build();
        NotifyRequest thieuRecipients = NotifyRequest.builder().eventCode("E").build();

        assertThatThrownBy(() -> service.send(thieuEventCode))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("eventCode");
        assertThatThrownBy(() -> service.send(thieuRecipients))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("recipients");

        verify(template, never()).send(anyString(), anyString(), any());
    }
}
