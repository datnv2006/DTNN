package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fis.notification.service.EmailService;
import com.fis.notification.service.impl.EmailServiceImpl;
import com.fis.notification.service.impl.GraphEmailServiceImpl;

/** {@code notify.mail.provider} chọn đúng bean khi cả Graph lẫn SMTP cùng tồn tại. */
class EmailNotifySenderProviderTest {

    private final EmailService graph = mock(GraphEmailServiceImpl.class);
    private final EmailService smtp = mock(EmailServiceImpl.class);

    @Test
    void graphLaMacDinhVaKhongPhanBietHoaThuong() {
        assertThat(EmailNotifySender.pick(List.of(smtp, graph), "GRAPH")).isSameAs(graph);
        assertThat(EmailNotifySender.pick(List.of(smtp, graph), " graph ")).isSameAs(graph);
    }

    @Test
    void smtpChonEmailServiceImpl() {
        assertThat(EmailNotifySender.pick(List.of(graph, smtp), "smtp")).isSameAs(smtp);
    }

    @Test
    void thieuBeanHoacGiaTriSaiThiKhongKhoiDong() {
        List<EmailService> chiGraph = List.of(graph);
        List<EmailService> caHai = List.of(graph, smtp);

        assertThatThrownBy(() -> EmailNotifySender.pick(chiGraph, "SMTP"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("spring.mail.host");
        assertThatThrownBy(() -> EmailNotifySender.pick(caHai, "GMAIL"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GRAPH hoặc SMTP");
        assertThatThrownBy(() -> EmailNotifySender.pick(caHai, null))
                .isInstanceOf(IllegalStateException.class);
    }
}
