package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.service.InboxStreamService;
import com.fis.notify.service.NotifyClientAppRouter;

/** Hộp thư WEB theo ứng dụng (14/10/2026). */
class WebNotifySenderTest {

    private final InboxStreamService stream = mock(InboxStreamService.class);
    private final NotifyClientAppRouter router = mock(NotifyClientAppRouter.class);
    private final WebNotifySender sender = new WebNotifySender(stream, router);

    private static SendContext ctx() {
        NtfTemplate t = new NtfTemplate();
        t.setModuleCode("DOC");
        t.setEventCode("DOC_SIGN_REQUEST");
        return SendContext.builder().recipient("hanx4").recipientType("USERNAME").title("T").body("B")
                .contentType("TEXT").template(t).link("/doc/1").build();
    }

    private static NotifyClientAppRouter.Route app(String code, String base) {
        return new NotifyClientAppRouter.Route(code, code, "WEB", base, null, null);
    }

    @Test
    void phan_he_chua_co_app_web_thi_no_address() {
        when(router.activeApps("WEB", "DOC")).thenReturn(List.of());

        SendOutcome out = sender.send(ctx());

        assertThat(out.getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
        assertThat(out.getErrorMessage()).contains("DOC").contains("app WEB");
        verify(stream, never()).push(anyString(), anyString(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void nhieu_app_web_moi_app_nhan_link_cua_minh() {
        when(router.activeApps("WEB", "DOC"))
                .thenReturn(List.of(app("DTNN_WEB", "http://10.15.24.72:8095"), app("PORTAL", "https://portal.vn/dtnn")));

        assertThat(sender.send(ctx()).getStatus()).isEqualTo(NotifySendStatus.SENT);

        ArgumentCaptor<Object> a = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Object> b = ArgumentCaptor.forClass(Object.class);
        verify(stream).push(eq("DTNN_WEB"), eq("hanx4"), a.capture());
        verify(stream).push(eq("PORTAL"), eq("hanx4"), b.capture());
        assertThat(((Map<String, Object>) a.getValue())).containsEntry("link", "http://10.15.24.72:8095/doc/1")
                .containsEntry("moduleCode", "DOC");
        assertThat(((Map<String, Object>) b.getValue())).containsEntry("link", "https://portal.vn/dtnn/doc/1");
    }

    @Test
    void sai_recipient_type_van_no_address_truoc_khi_tra_app() {
        SendContext c = SendContext.builder().recipient("a@x.vn").recipientType("EMAIL").template(new NtfTemplate()).build();
        assertThat(sender.send(c).getStatus()).isEqualTo(NotifySendStatus.NO_ADDRESS);
        verify(router, never()).activeApps(anyString(), anyString());
    }
}
