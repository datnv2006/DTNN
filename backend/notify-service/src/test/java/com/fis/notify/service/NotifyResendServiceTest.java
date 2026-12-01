package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import com.fis.core.helper.MessageHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.sender.NotifySender;
import com.fis.notify.sender.NotifySenderRegistry;
import com.fis.notify.sender.SendContext;
import com.fis.notify.sender.SendOutcome;

import jakarta.validation.ValidationException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotifyResendServiceTest {

    @Mock
    private MongoTemplate mongo;
    @Mock
    private NotifySenderRegistry registry;
    @Mock
    private NotifySender smsSender;
    @Mock
    private MessageHelper messageHelper;

    private NotifyResendService service;

    @BeforeEach
    void setUp() {
        service = new NotifyResendService(mongo, registry, new NotifyProperties(), messageHelper);
        when(registry.find("SMS")).thenReturn(Optional.of(smsSender));
        when(messageHelper.getMessage(any(String.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static NotifySendLog row(String status, int attempt, int max) {
        Instant t0 = Instant.parse("2026-10-14T01:00:00Z");
        return NotifySendLog.builder()
                .id("L1").channelCode("SMS").moduleCode("IMPORT").senderCode("FAKE_SMS_GATEWAY")
                .recipient("0912345678").recipientType("PHONE")
                .renderedBody("DTNN: Phieu nhap kho 01 da duoc duyet").contentType("TEXT")
                .variables(Map.of("docNo", "01")).extra(Map.of("docHeaderId", "9"))
                .status(status).errorMessage("CALL_FAILED - timeout").requestId("req-1")
                .attemptCount(attempt).maxAttempts(max).retryIntervalSec(120)
                .createdAt(t0).lastAttemptAt(t0)
                .build();
    }

    private void claimReturns(NotifySendLog first, NotifySendLog... rest) {
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(NotifySendLog.class))).thenReturn(first, rest);
    }

    @Test
    @DisplayName("Job: gửi lại thành công -> SENT, attemptCount+1, lịch sử giữ lỗi lần trước, gửi đúng nội dung cũ")
    void job_gui_lai_thanh_cong() {
        NotifySendLog r = row(NotifySendStatus.RETRYING.name(), 1, 4);
        claimReturns(r, (NotifySendLog) null);
        when(smsSender.send(any())).thenReturn(SendOutcome.sentViaProvider("{\"code\":0}"));

        assertThat(service.retryDue()).isEqualTo(1);

        ArgumentCaptor<SendContext> ctx = ArgumentCaptor.forClass(SendContext.class);
        verify(smsSender).send(ctx.capture());
        assertThat(ctx.getValue().getBody()).isEqualTo("DTNN: Phieu nhap kho 01 da duoc duyet");
        assertThat(ctx.getValue().getTemplate().getSenderCode()).as("đi đúng gateway của lượt đầu")
                .isEqualTo("FAKE_SMS_GATEWAY");
        assertThat(ctx.getValue().getExtra()).containsEntry("docHeaderId", "9");
        assertThat(r.getStatus()).isEqualTo(NotifySendStatus.SENT.name());
        assertThat(r.getAttemptCount()).isEqualTo(2);
        assertThat(r.getNextRetryAt()).isNull();
        assertThat(r.getErrorMessage()).isNull();
        assertThat(r.getAttemptHistory()).singleElement()
                .satisfies(a -> assertThat(a.errorMessage()).isEqualTo("CALL_FAILED - timeout"));
        verify(mongo).save(r);
    }

    @Test
    @DisplayName("Job: lỗi tạm thời còn lượt -> RETRYING hẹn +RETRY_INTERVAL_SEC; hết lượt -> FAILED")
    void job_loi_tam_thoi_con_luot_va_het_luot() {
        NotifySendLog conLuot = row(NotifySendStatus.RETRYING.name(), 1, 3);
        NotifySendLog hetLuot = row(NotifySendStatus.RETRYING.name(), 2, 3);
        claimReturns(conLuot, hetLuot, null);
        when(smsSender.send(any())).thenReturn(SendOutcome.failedTransient("CALL_FAILED - 503"));

        assertThat(service.retryDue()).isEqualTo(2);

        assertThat(conLuot.getStatus()).isEqualTo(NotifySendStatus.RETRYING.name());
        assertThat(conLuot.getNextRetryAt()).isEqualTo(conLuot.getLastAttemptAt().plusSeconds(120));
        assertThat(hetLuot.getStatus()).isEqualTo(NotifySendStatus.FAILED.name());
        assertThat(hetLuot.getAttemptCount()).isEqualTo(3);
        assertThat(hetLuot.getNextRetryAt()).isNull();
    }

    @Test
    @DisplayName("Job: lỗi không tạm thời (gateway báo sai số) -> FAILED ngay dù còn lượt")
    void job_loi_nghiep_vu_dung_ngay() {
        NotifySendLog r = row(NotifySendStatus.RETRYING.name(), 1, 4);
        claimReturns(r, (NotifySendLog) null);
        when(smsSender.send(any())).thenReturn(SendOutcome.failedViaProvider("BUSINESS_ERROR", "{\"code\":1}"));

        service.retryDue();

        assertThat(r.getStatus()).isEqualTo(NotifySendStatus.FAILED.name());
        assertThat(r.getProviderResponse()).isEqualTo("{\"code\":1}");
    }

    @Test
    @DisplayName("Bấm tay: lượt FAILED đã hết lượt vẫn gửi được đúng 1 lượt nữa, ghi người bấm")
    void bam_tay_cap_them_mot_luot() {
        NotifySendLog r = row(NotifySendStatus.RETRYING.name(), 4, 4);
        claimReturns(r);
        when(smsSender.send(any())).thenReturn(SendOutcome.failedTransient("CALL_FAILED - timeout"));

        NotifySendLog out = service.resend("L1", "admin_dtnn");

        assertThat(out.getAttemptCount()).isEqualTo(5);
        assertThat(out.getMaxAttempts()).isEqualTo(5);
        assertThat(out.getStatus()).as("lượt tay lỗi không tự xếp lịch tiếp").isEqualTo(NotifySendStatus.FAILED.name());
        assertThat(out.getLastAttemptBy()).isEqualTo("admin_dtnn");
    }

    @Test
    @DisplayName("Bấm tay: id không có -> notFound; có nhưng không gửi lại được (SENT/WEB/không nội dung) -> notAllowed")
    void bam_tay_tu_choi() {
        claimReturns(null);
        when(mongo.exists(any(Query.class), eq(NotifySendLog.class))).thenReturn(false, true);

        assertThatThrownBy(() -> service.resend("X", "u")).isInstanceOf(ValidationException.class)
                .hasMessage("notifySendLog.notFound");
        assertThatThrownBy(() -> service.resend("L1", "u")).isInstanceOf(ValidationException.class)
                .hasMessage("notifySendLog.resend.notAllowed");
        verify(smsSender, never()).send(any());
    }

    @Test
    @DisplayName("Không còn dòng tới hạn -> không gửi gì")
    void khong_co_gi_toi_han() {
        claimReturns(null);
        assertThat(service.retryDue()).isZero();
        verify(smsSender, never()).send(any());
    }

    @Test
    @DisplayName("Chính sách: chỉ EMAIL/SMS/MOBILE; WEB lỗi tạm thời cũng không gửi lại")
    void web_khong_gui_lai() {
        NotifySendLog web = NotifySendLog.builder().channelCode("WEB").attemptCount(1).maxAttempts(4).build();
        NotifyRetryPolicy.apply(web, SendOutcome.failedTransient("x"), Instant.now());
        assertThat(web.getStatus()).isEqualTo(NotifySendStatus.FAILED.name());
        assertThat(List.of("EMAIL", "SMS", "MOBILE")).isNotEmpty().allMatch(NotifyRetryPolicy.RETRY_CHANNELS::contains);
    }
}
