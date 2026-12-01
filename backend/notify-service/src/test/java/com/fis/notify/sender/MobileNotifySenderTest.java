package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fis.notify.document.NotifyDeviceToken;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.service.MobileDeviceTokenService;
import com.fis.notify.service.NotifyClientAppRouter;
import com.fis.notify.service.NotifyClientAppRouter.Route;

/**
 * Kênh MOBILE định tuyến theo app: chỉ gửi máy thuộc app phục vụ phân hệ của template, mỗi máy bằng
 * credential + base URL của app mình; token chết thì xoá; một máy nhận là SENT.
 */
class MobileNotifySenderTest {

    private static final String MODULE = "DOC";
    private static final Route APP_A = new Route("APP_A", "App A", "MOBILE", "dtnn://", "proj-a", "ENC-A");
    private static final Route APP_B = new Route("APP_B", "App B", "MOBILE", "appb://sub", "proj-b", "ENC-B");

    private FcmClient fcm;
    private MobileDeviceTokenService tokens;
    private NotifyClientAppRouter router;
    private MobileNotifySender sender;

    @BeforeEach
    void setUp() {
        fcm = mock(FcmClient.class);
        tokens = mock(MobileDeviceTokenService.class);
        router = mock(NotifyClientAppRouter.class);
        sender = new MobileNotifySender(fcm, tokens, router);
        when(router.activeApps("MOBILE", MODULE)).thenReturn(List.of(APP_A));
    }

    private static SendContext ctx(String recipientType) {
        NtfTemplate t = new NtfTemplate();
        t.setModuleCode(MODULE);
        return SendContext.builder().recipient("user1").recipientType(recipientType).template(t)
                .title("Tiêu đề").body("<p>Xin &amp; chào</p><p>dòng 2</p>").contentType("HTML")
                .link("/doc/12").correlationId("DOC_HEADER:12:sign")
                .extra(Map.of("docHeaderId", 12, "nested", Map.of("a", 1))).build();
    }

    private static NotifyDeviceToken device(String token, String appCode) {
        return NotifyDeviceToken.builder().token(token).username("user1").appCode(appCode).build();
    }

    private static FcmClient.Result ok() {
        return new FcmClient.Result(true, 200, null, "{\"name\":\"m1\"}", false);
    }

    @Test
    @DisplayName("recipientType khác USERNAME -> NO_ADDRESS, không tra app")
    void sai_recipient_type() {
        assertThat(sender.send(ctx("PHONE")).getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
        verify(router, never()).activeApps(any(), any());
    }

    @Test
    @DisplayName("Phân hệ chưa khai app MOBILE nào -> NO_ADDRESS nêu rõ phân hệ + bảng NTF_CLIENT_APP")
    void phan_he_chua_co_app() {
        when(router.activeApps("MOBILE", MODULE)).thenReturn(List.of());

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
        assertThat(out.getErrorMessage()).contains("Phân hệ DOC chưa khai app MOBILE nào (NTF_CLIENT_APP)");
        verify(tokens, never()).findByUsername(any());
    }

    @Test
    @DisplayName("Template không có phân hệ -> NO_ADDRESS, không ném")
    void khong_co_template() {
        SendContext c = SendContext.builder().recipient("user1").recipientType("USERNAME").title("t").body("b").build();
        when(router.activeApps("MOBILE", null)).thenReturn(List.of());
        assertThat(sender.send(c).getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
    }

    @Test
    @DisplayName("Máy thuộc app khác / chưa có appCode (token cũ) -> NO_ADDRESS, không gọi FCM")
    void may_khong_thuoc_app_cua_phan_he() {
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-other-1234", "APP_C"),
                device("tok-legacy-1234", null)));

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
        assertThat(out.getErrorMessage()).contains("APP_A");
        verify(fcm, never()).send(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Hai app cùng phục vụ phân hệ: mỗi máy gửi bằng app của nó, link = base+path theo app, máy app ngoài bị bỏ")
    @SuppressWarnings("unchecked")
    void hai_app_loc_may_va_link_theo_app() {
        when(router.activeApps("MOBILE", MODULE)).thenReturn(List.of(APP_A, APP_B));
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-a-12345678", "APP_A"),
                device("tok-b-12345678", "APP_B"), device("tok-c-12345678", "APP_C")));
        when(fcm.send(any(), any(), any(), any(), anyMap())).thenReturn(ok());

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.SENT);
        ArgumentCaptor<Map<String, String>> dataA = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, String>> dataB = ArgumentCaptor.forClass(Map.class);
        verify(fcm).send(eq(APP_A), eq("tok-a-12345678"), eq("Tiêu đề"), eq("Xin & chào\ndòng 2"), dataA.capture());
        verify(fcm).send(eq(APP_B), eq("tok-b-12345678"), any(), any(), dataB.capture());
        verify(fcm, never()).send(any(), eq("tok-c-12345678"), any(), any(), any());
        // base kết thúc "://" -> bỏ '/' đầu của path; base có tiền tố -> nối thẳng.
        assertThat(dataA.getValue()).containsEntry("link", "dtnn://doc/12").containsEntry("appCode", "APP_A")
                .containsEntry("docHeaderId", "12").containsEntry("correlationId", "DOC_HEADER:12:sign")
                .doesNotContainKey("nested");
        assertThat(dataB.getValue()).containsEntry("link", "appb://sub/doc/12").containsEntry("appCode", "APP_B");
        assertThat(out.getProviderResponse()).contains("APP_A").contains("APP_B");
    }

    @Test
    @DisplayName("App thiếu credential -> máy đó lỗi kèm lý do (không ném); máy app khác vẫn gửi -> SENT")
    void app_thieu_credential() {
        when(router.activeApps("MOBILE", MODULE)).thenReturn(List.of(APP_A, APP_B));
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-a-12345678", "APP_A"),
                device("tok-b-12345678", "APP_B")));
        when(fcm.send(eq(APP_A), any(), any(), any(), anyMap())).thenReturn(ok());
        when(fcm.send(eq(APP_B), any(), any(), any(), anyMap())).thenReturn(
                new FcmClient.Result(false, 0, FcmClient.ERR_NO_CREDENTIAL, "App 'APP_B' chưa khai credential", false));

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.SENT);
        assertThat(out.getProviderResponse()).contains("NO_CREDENTIAL").contains("chưa khai credential");
        verify(tokens, never()).removeInvalid(any());
    }

    @Test
    @DisplayName("Mọi máy lỗi -> FAILED kèm phản hồi FCM, không xoá token khi lỗi không phải token chết")
    void moi_may_loi() {
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-1234567890", "APP_A")));
        when(fcm.send(any(), any(), any(), any(), anyMap()))
                .thenReturn(new FcmClient.Result(false, 403, "PERMISSION_DENIED", "{\"error\":{}}", false));

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.FAILED);
        assertThat(out.getProviderResponse()).contains("PERMISSION_DENIED");
        verify(tokens, never()).removeInvalid(any());
    }

    @Test
    @DisplayName("1 máy OK + 1 máy UNREGISTERED -> SENT và xoá token chết; xoá lỗi Mongo vẫn không ném")
    void token_chet() {
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-ok-123456789", "APP_A"),
                device("tok-dead-987654321", "APP_A")));
        when(fcm.send(any(), eq("tok-ok-123456789"), any(), any(), anyMap())).thenReturn(ok());
        when(fcm.send(any(), eq("tok-dead-987654321"), any(), any(), anyMap()))
                .thenReturn(new FcmClient.Result(false, 404, "UNREGISTERED", "{}", true));
        doThrow(new RuntimeException("mongo down")).when(tokens).removeInvalid(any());

        SendOutcome out = sender.send(ctx("USERNAME"));

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.SENT);
        assertThat(out.getProviderResponse()).contains("UNREGISTERED");
        verify(tokens).removeInvalid("tok-dead-987654321");
    }

    @Test
    @DisplayName("Khoá FCM cấm bị bỏ; extra không giả được appCode; không có link thì không có data.link")
    @SuppressWarnings("unchecked")
    void bo_khoa_cam_va_khong_gia_app_code() {
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-ok-123456789", "APP_A")));
        when(fcm.send(any(), any(), any(), any(), anyMap())).thenReturn(ok());
        NtfTemplate t = new NtfTemplate();
        t.setModuleCode(MODULE);
        SendContext c = SendContext.builder().recipient("user1").recipientType("USERNAME").template(t)
                .title("t").body("b")
                .extra(Map.of("from", "x", "google.sent_time", "1", "gcm.n.e", "1", "message_type", "x", "ok", "1",
                        "appCode", "APP_EVIL"))
                .build();

        sender.send(c);

        ArgumentCaptor<Map<String, String>> data = ArgumentCaptor.forClass(Map.class);
        verify(fcm).send(any(), any(), any(), any(), data.capture());
        assertThat(data.getValue()).containsOnlyKeys("ok", "appCode").containsEntry("appCode", "APP_A");
    }

    @Test
    @DisplayName("extra KHÔNG tiêm được link/appCode/correlationId (mọi kiểu chữ) khi template không có link")
    @SuppressWarnings("unchecked")
    void extra_khong_tiem_link() {
        when(tokens.findByUsername("user1")).thenReturn(List.of(device("tok-ok-123456789", "APP_A")));
        when(fcm.send(any(), any(), any(), any(), anyMap())).thenReturn(ok());
        NtfTemplate t = new NtfTemplate();
        t.setModuleCode(MODULE);
        SendContext c = SendContext.builder().recipient("user1").recipientType("USERNAME").template(t)
                .title("t").body("b")
                .extra(Map.of("link", "https://evil", "LINK", "https://evil2", "CorrelationID", "x", "ok", "1"))
                .build();

        sender.send(c);

        ArgumentCaptor<Map<String, String>> data = ArgumentCaptor.forClass(Map.class);
        verify(fcm).send(any(), any(), any(), any(), data.capture());
        assertThat(data.getValue()).containsOnlyKeys("ok", "appCode").doesNotContainKey("link")
                .doesNotContainKey("correlationId");
    }

    @Test
    @DisplayName("Nội dung TEXT giữ nguyên")
    void text_giu_nguyen() {
        assertThat(MobileNotifySender.plainText("<b>x</b>", "TEXT")).isEqualTo("<b>x</b>");
    }

    @Test
    @DisplayName("HTML: mỗi dãy khoảng trắng có xuống dòng gộp về đúng 1 dòng mới, khoảng trắng thường giữ 1 dấu cách")
    void html_gop_xuong_dong() {
        assertThat(MobileNotifySender.plainText("<p>Phiếu  A </p>\r\n\n <div>\tKho&nbsp;B</div><br/>  ", "HTML"))
                .isEqualTo("Phiếu A\nKho B");
        assertThat(MobileNotifySender.collapseLineBreaks("a \f\n\u000B b\tc  d")).isEqualTo("a\nb\tc  d");
        assertThat(MobileNotifySender.collapseLineBreaks(" \r ")).isEqualTo(" \r ");
    }
}
