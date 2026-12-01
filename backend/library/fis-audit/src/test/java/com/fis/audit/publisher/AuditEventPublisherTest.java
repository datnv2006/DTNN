package com.fis.audit.publisher;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fis.audit.config.properties.AuditProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fis.common.model.audit.AuditEventMessage;
import com.fis.common.model.audit.AuditFieldChange;
import com.fis.messaging.core.MessagePublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AuditEventPublisher}.
 *
 * <p>Trọng tâm là hai bảo đảm mà nghiệp vụ dựa vào: (1) publish đúng connection/topic/key,
 * (2) mọi lỗi đều bị nuốt và rơi xuống logger fallback thay vì ném ngược ra luồng nghiệp vụ.</p>
 *
 * @since 11/08/2026
 */
@ExtendWith(MockitoExtension.class)
class AuditEventPublisherTest {

    private static final String CONNECTION = "audit";
    private static final String TOPIC = "dtnn.audit.entity-change";

    @Mock
    private MessagePublisher messagePublisher;

    @Mock
    private ObjectProvider<MessagePublisher> messagePublisherProvider;

    private ObjectMapper objectMapper;
    private AuditProperties properties;
    private AuditEventPublisher publisher;

    private Logger fallbackLogger;
    private ListAppender<ILoggingEvent> fallbackAppender;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        properties = new AuditProperties();
        properties.setEnabled(true);
        properties.getKafka().setConnection(CONNECTION);
        properties.getKafka().setTopic(TOPIC);
        publisher = new AuditEventPublisher(messagePublisherProvider, objectMapper, properties);

        // Bắt output của logger 'audit-fallback' để khẳng định đường phục hồi có chạy
        fallbackLogger = (Logger) LoggerFactory.getLogger("audit-fallback");
        fallbackAppender = new ListAppender<>();
        fallbackAppender.start();
        fallbackLogger.addAppender(fallbackAppender);
        fallbackLogger.setLevel(Level.ERROR);
    }

    @AfterEach
    void tearDown() {
        fallbackLogger.detachAppender(fallbackAppender);
    }

    @Test
    void publish_gui_dung_connection_topic_va_key_theo_bang_va_dong() {
        when(messagePublisherProvider.getIfAvailable()).thenReturn(messagePublisher);
        AuditEventMessage event = sampleEvent("evt-1", "PLAN", "42");

        publisher.publish(List.of(event));

        // key phải là tableName#rowid: cùng một dòng dữ liệu luôn vào cùng partition -> giữ thứ tự diff
        verify(messagePublisher).publishToKafka(eq(CONNECTION), eq(TOPIC), eq("PLAN#42"), eq(event), isNull());
        assertThat(fallbackAppender.list).isEmpty();
    }

    @Test
    void publish_gui_tung_message_rieng_cho_moi_su_kien_trong_lo() {
        when(messagePublisherProvider.getIfAvailable()).thenReturn(messagePublisher);

        publisher.publish(List.of(
                sampleEvent("evt-1", "PLAN", "1"),
                sampleEvent("evt-2", "PLAN", "2"),
                sampleEvent("evt-3", "GOODS", "9")));

        verify(messagePublisher, times(3))
                .publishToKafka(eq(CONNECTION), eq(TOPIC), any(), any(), isNull());
    }

    @Test
    void publish_loi_kafka_khong_nem_ra_ngoai_va_ghi_fallback() {
        when(messagePublisherProvider.getIfAvailable()).thenReturn(messagePublisher);
        doThrow(new IllegalStateException("broker down"))
                .when(messagePublisher).publishToKafka(any(), any(), any(), any(), any());

        AuditEventMessage event = sampleEvent("evt-boom", "PLAN", "7");

        // Nghiệp vụ đã commit xong; lỗi ghi vết tuyệt đối không được lan ngược ra
        assertThatCode(() -> publisher.publish(List.of(event))).doesNotThrowAnyException();

        assertThat(fallbackAppender.list).hasSize(1);
        String line = fallbackAppender.list.get(0).getFormattedMessage();
        // mỗi dòng fallback phải là JSON đầy đủ, nạp lại thẳng vào Kafka được
        assertThat(line).doesNotContain("\n");
        AuditEventMessage replayed = readBack(line);
        assertThat(replayed.getEventId()).isEqualTo("evt-boom");
        assertThat(replayed.getTableName()).isEqualTo("PLAN");
        assertThat(replayed.getListField()).hasSize(1);
    }

    @Test
    void publish_khong_co_MessagePublisher_thi_ca_lo_roi_xuong_fallback() {
        when(messagePublisherProvider.getIfAvailable()).thenReturn(null);

        publisher.publish(List.of(sampleEvent("evt-1", "PLAN", "1"), sampleEvent("evt-2", "PLAN", "2")));

        assertThat(fallbackAppender.list).hasSize(2);
        verifyNoInteractions(messagePublisher);
    }

    @Test
    void publish_tat_fallback_file_thi_khong_ghi_gi_va_van_khong_nem_loi() {
        properties.setFallbackFileEnabled(false);
        when(messagePublisherProvider.getIfAvailable()).thenReturn(messagePublisher);
        doThrow(new IllegalStateException("broker down"))
                .when(messagePublisher).publishToKafka(any(), any(), any(), any(), any());

        assertThatCode(() -> publisher.publish(List.of(sampleEvent("evt-1", "PLAN", "1"))))
                .doesNotThrowAnyException();

        assertThat(fallbackAppender.list).isEmpty();
    }

    @Test
    void publish_danh_sach_rong_hoac_null_thi_khong_cham_toi_Kafka() {
        publisher.publish(null);
        publisher.publish(List.of());

        verifyNoInteractions(messagePublisherProvider, messagePublisher);
    }

    private AuditEventMessage sampleEvent(String eventId, String table, String rowid) {
        return AuditEventMessage.builder()
                .eventId(eventId)
                .schemaVersion(AuditEventMessage.CURRENT_SCHEMA_VERSION)
                .serviceName("import-service")
                .actionDatetime(LocalDateTime.of(2026, 8, 11, 14, 52, 43))
                .userId("hanx4")
                .ipAddress("10.15.24.1")
                .uriPath("/api/plan/update")
                .action(AuditEventMessage.ACTION_UPDATE)
                .tableName(table)
                .rowid(rowid)
                .listField(List.of(AuditFieldChange.builder()
                        .fieldName("APPROVAL_STATUS")
                        .fieldValue("DRAFT")
                        .newFieldValue("APPROVED")
                        .build()))
                .build();
    }

    private AuditEventMessage readBack(String json) {
        try {
            return objectMapper.readValue(json, AuditEventMessage.class);
        } catch (Exception ex) {
            throw new AssertionError("Dòng fallback không phải JSON hợp lệ: " + json, ex);
        }
    }
}
