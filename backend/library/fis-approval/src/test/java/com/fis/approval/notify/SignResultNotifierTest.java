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

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import com.fis.approval.model.ApprovalTarget;
import com.fis.messaging.core.MessagePublisher;

/** Thông báo KẾT QUẢ ký cho người lập: đúng sự kiện theo phân hệ, đúng người nhận, không tự báo cho mình. */
class SignResultNotifierTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<MessagePublisher> provider = mock(ObjectProvider.class);
    private final MessagePublisher publisher = mock(MessagePublisher.class);
    private final SignRequestNotifier notifier = new SignRequestNotifier(provider, mock(ObjectProvider.class));

    private static ApprovalTarget target(String owner, String initiator) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(645L).displayCode("BBBGK-0007")
                .displayName("Biên bản bàn giao kho").owner(owner).initiator(initiator)
                .notifyEvent("DOC_SIGN_REQUEST").notifyModule("DOC")
                .notifyExtra(Map.of("docHeaderId", 645L, "menuCode", "NHAP_HANG_QT")).build();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sent() {
        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishToKafka(eq(SignRequestNotifier.DEFAULT_KAFKA_TOPIC), anyString(), payload.capture(),
                isNull());
        return (Map<String, Object>) payload.getValue();
    }

    @Test
    @DisplayName("Ký xong bước -> DOC_STEP_SIGNED cho người lập (owner), biến có stepName/senderName/notifyExtra")
    @SuppressWarnings("unchecked")
    void ky_xong_buoc() {
        when(provider.getIfAvailable()).thenReturn(publisher);

        notifier.stepSigned(target("nguoilap", "nguoiky"), "thuKho", "Thủ kho ký", "nguoiky");

        Map<String, Object> req = sent();
        assertThat(req).containsEntry("eventCode", "DOC_STEP_SIGNED").containsEntry("recipients", List.of("nguoilap"))
                .containsEntry("correlationId", "DOC_HEADER:645:thuKho:SIGNED");
        assertThat((Map<String, Object>) req.get("variables")).containsEntry("stepName", "Thủ kho ký")
                .containsEntry("senderName", "nguoiky").containsEntry("menuCode", "NHAP_HANG_QT")
                .containsEntry("docHeaderId", "645");
    }

    @Test
    @DisplayName("Từ chối -> DOC_REJECTED kèm lý do; không có owner thì gửi initiator")
    @SuppressWarnings("unchecked")
    void tu_choi() {
        when(provider.getIfAvailable()).thenReturn(publisher);

        notifier.rejected(target(null, "nguoilap"), "thuKho", "Thủ kho ký", "nguoiky", "Sai số lượng");

        Map<String, Object> req = sent();
        assertThat(req).containsEntry("eventCode", "DOC_REJECTED").containsEntry("recipients", List.of("nguoilap"));
        assertThat((Map<String, Object>) req.get("variables")).containsEntry("reason", "Sai số lượng");
    }

    @Test
    @DisplayName("Duyệt xong -> DOC_APPROVED")
    void duyet_xong() {
        when(provider.getIfAvailable()).thenReturn(publisher);

        notifier.approved(target("nguoilap", null), "Lãnh đạo ký", "lanhdao");

        assertThat(sent()).containsEntry("eventCode", "DOC_APPROVED");
    }

    @Test
    @DisplayName("Người lập tự ký / hồ sơ không bật thông báo -> không gửi")
    void khong_gui() {
        when(provider.getIfAvailable()).thenReturn(publisher);

        notifier.stepSigned(target("nguoilap", null), "s", "S", "NguoiLap");
        notifier.approved(ApprovalTarget.builder().ownerTable("X").ownerId(1L).owner("a").notifyModule("DOC").build(),
                null, "b");

        verify(publisher, never()).publishToKafka(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("Lỗi lấy publisher / gửi -> KHÔNG ném (thông báo không được làm hỏng việc duyệt)")
    void loi_khong_nem() {
        when(provider.getIfAvailable()).thenThrow(new IllegalStateException("2 bean MessagePublisher"));

        org.assertj.core.api.Assertions.assertThatCode(
                () -> notifier.approved(target("nguoilap", null), "S", "lanhdao")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Đang trong transaction -> chỉ gửi sau commit")
    void gui_sau_commit() {
        when(provider.getIfAvailable()).thenReturn(publisher);
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            notifier.approved(target("nguoilap", null), "S", "lanhdao");
            verify(publisher, never()).publishToKafka(anyString(), anyString(), any(), any());

            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            assertThat(sent()).containsEntry("eventCode", "DOC_APPROVED");
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
