package com.fis.audit.listener;

import com.fis.messaging.core.MessagingClientRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * DLQ audit: giữ NGUYÊN key + value gốc, gắn đủ 5 header vận hành, và không bao giờ ném (DLQ hỏng không
 * được làm nghẽn partition chính).
 */
class AuditDeadLetterPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> template = mock(KafkaTemplate.class);
    private final MessagingClientRegistry registry = mock(MessagingClientRegistry.class);
    private final AuditDeadLetterPublisher publisher =
            new AuditDeadLetterPublisher(registry, "dtnn.audit.entity-change.dlq", "auditdlq");

    private final ConsumerRecord<String, String> original =
            new ConsumerRecord<>("dtnn.audit.entity-change", 2, 41L, "PLAN#42", "{ hong");

    @Test
    @SuppressWarnings("unchecked")
    void giu_nguyen_ban_tin_va_gan_header() {
        when(registry.kafka("auditdlq")).thenReturn(template);
        when(template.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        assertThat(publisher.publish(original, "unknown-appCode: LA")).isTrue();

        ArgumentCaptor<ProducerRecord<String, Object>> sent = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template).send(sent.capture());
        ProducerRecord<String, Object> r = sent.getValue();
        assertThat(r.topic()).isEqualTo("dtnn.audit.entity-change.dlq");
        assertThat(r.key()).isEqualTo("PLAN#42");
        assertThat(r.value()).isEqualTo("{ hong");
        assertThat(header(r, AuditDeadLetterPublisher.HEADER_ERROR_REASON)).isEqualTo("unknown-appCode: LA");
        assertThat(header(r, AuditDeadLetterPublisher.HEADER_ORIGINAL_TOPIC)).isEqualTo("dtnn.audit.entity-change");
        assertThat(header(r, AuditDeadLetterPublisher.HEADER_ORIGINAL_PARTITION)).isEqualTo("2");
        assertThat(header(r, AuditDeadLetterPublisher.HEADER_ORIGINAL_OFFSET)).isEqualTo("41");
        assertThat(header(r, AuditDeadLetterPublisher.HEADER_FAILED_AT)).isNotBlank();
    }

    @Test
    void dlq_hong_thi_tra_false_khong_nem() {
        when(registry.kafka("auditdlq")).thenThrow(new IllegalStateException("không có connection auditdlq"));

        assertThat(publisher.publish(original, "missing-appCode")).isFalse();
    }

    private static String header(ProducerRecord<String, Object> r, String name) {
        return new String(r.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }
}
