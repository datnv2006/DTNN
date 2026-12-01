package com.fis.approval.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.messaging.core.MessagePublisher;

/**
 * {@code notifyExtra} phải sang được biến mẫu — {@code NTF_TEMPLATE.LINK_TEMPLATE} chỉ đọc {@code variables}, thiếu là
 * link {@code /report/viewer/${reportConfigCode}?instanceId=${reportInstanceId}} vỡ và thông báo không bấm mở được.
 */
class SignRequestNotifierTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<MessagePublisher> provider = mock(ObjectProvider.class);
    private final MessagePublisher publisher = mock(MessagePublisher.class);
    private final SignRequestNotifier notifier = new SignRequestNotifier(provider, mock(ObjectProvider.class));

    @Test
    @DisplayName("notifyExtra vào variables dạng CHUỖI (không '1,234'), không đè biến chuẩn, vẫn nằm trong extra")
    @SuppressWarnings("unchecked")
    void notify_extra_sang_bien_mau() {
        when(provider.getIfAvailable()).thenReturn(publisher);
        ApprovalTarget target = ApprovalTarget.builder()
                .ownerTable("REPORT_INSTANCE").ownerId(1234L)
                .displayCode("BC01").displayName("Báo cáo 01")
                .notifyEvent("REPORT_SIGN_REQUEST").notifyModule("REPORT")
                .notifyExtra(Map.of("reportInstanceId", 1234L, "reportConfigCode", "CFG_A", "code", "KHONG_DE"))
                .build();

        notifier.signRequested(target, new AssignedTask("t1", "step1", "Ký", "nguoiky"), "nguoilap");

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishToKafka(eq(SignRequestNotifier.DEFAULT_KAFKA_TOPIC), eq("REPORT_INSTANCE:1234"),
                payload.capture(), isNull());
        Map<String, Object> request = (Map<String, Object>) payload.getValue();
        Map<String, Object> variables = (Map<String, Object>) request.get("variables");
        assertThat(variables)
                .containsEntry("reportInstanceId", "1234")
                .containsEntry("reportConfigCode", "CFG_A")
                .containsEntry("code", "BC01");
        assertThat((Map<String, Object>) request.get("extra")).containsEntry("reportInstanceId", 1234L);
    }

    @Test
    @DisplayName("Không có notifyExtra -> vẫn gửi bình thường")
    void khong_co_notify_extra() {
        when(provider.getIfAvailable()).thenReturn(publisher);
        ApprovalTarget target = ApprovalTarget.builder()
                .ownerTable("DOC_HEADER").ownerId(5L).notifyEvent("DOC_SIGN_REQUEST").build();

        notifier.signRequested(target, new AssignedTask("t1", "step1", "Ký", "nguoiky"), "nguoilap");

        verify(publisher).publishToKafka(eq(SignRequestNotifier.DEFAULT_KAFKA_TOPIC), anyString(), any(), isNull());
    }

    @Test
    @DisplayName("Có kafka-connection -> dùng connection đó, topic cấu hình được; không còn gọi Rabbit")
    void connection_va_topic_cau_hinh_duoc() {
        when(provider.getIfAvailable()).thenReturn(publisher);
        org.springframework.test.util.ReflectionTestUtils.setField(notifier, "kafkaConnection", "notify");
        org.springframework.test.util.ReflectionTestUtils.setField(notifier, "kafkaTopic", "t.custom");
        ApprovalTarget target = ApprovalTarget.builder()
                .ownerTable("DOC_HEADER").ownerId(5L).notifyEvent("DOC_SIGN_REQUEST").build();

        notifier.signRequested(target, new AssignedTask("t1", "step1", "Ký", "nguoiky"), "nguoilap");

        verify(publisher).publishToKafka(eq("notify"), eq("t.custom"), eq("DOC_HEADER:5"), any(), isNull());
        verify(publisher, never()).publishToRabbit(anyString(), anyString(), any(), any());
    }
}
