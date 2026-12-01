package com.fis.notify.sender;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fis.notification.model.EmailMessage;
import com.fis.notification.service.EmailService;
import com.fis.notification.service.impl.EmailServiceImpl;
import com.fis.notification.service.impl.GraphEmailServiceImpl;
import com.fis.notify.config.properties.NotifyProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * Kênh EMAIL — gửi qua {@code EmailService} của {@code fis-notification}.
 *
 * <p><b>Đường gửi chọn bằng {@code notify.mail.provider}</b> (từ 14/10/2026):
 * <ul>
 *   <li>{@code GRAPH} (mặc định) — {@code GraphEmailServiceImpl}, hộp thư {@code mail-graph.sender}.</li>
 *   <li>{@code SMTP} — {@code EmailServiceImpl} qua {@code spring.mail.*}; From = tài khoản đăng nhập
 *       SMTP, tên hiển thị/reply-to lấy từ {@code notification.mail.*}. Dùng thử bằng Gmail.</li>
 * </ul>
 * Cả hai bean cùng tồn tại (backend.yml luôn khai {@code mail-graph.tenant-id} và
 * {@code spring.mail.host}) nên KHÔNG tiêm thẳng {@code EmailService} — trùng bean, service không lên.
 *
 * <p><b>Gửi ĐỒNG BỘ ({@code send}) chứ không {@code sendAsync}.</b> Async là fire-and-forget: lỗi
 * chỉ vào log của thư viện, hàm trả về ngay và engine sẽ ghi {@code SENT} cho một lượt gửi có thể
 * đã thất bại — log gửi nói dối là mất luôn giá trị của cả màn tra cứu. Đồng bộ chậm hơn nhưng
 * đúng; và bản thân listener đã chạy ngoài luồng request nên không ai phải chờ.
 *
 * <p><b>KHÔNG tự tra danh bạ.</b> Địa chỉ email phải do bên phát sự kiện truyền
 * ({@code recipientType=EMAIL}); nó biết ngữ cảnh, còn engine thì không. Truyền sai loại định
 * danh thì trả {@code NO_ADDRESS} để đọc được ở màn tra log, không đoán.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
public class EmailNotifySender implements NotifySender {

    public static final String CHANNEL = "EMAIL";

    /** Nhận diện địa chỉ email đủ dùng để chặn rác — KHÔNG phải kiểm tra RFC 5322 đầy đủ. */
    private static final String EMAIL_PATTERN = "^[^@\\s]+@[^@\\s.]+\\.[^@\\s]+$";

    private static final String CONTENT_TYPE_HTML = "HTML";

    private final EmailService emailService;

    public EmailNotifySender(List<EmailService> emailServices, NotifyProperties props) {
        this.emailService = pick(emailServices, props.getMail().getProvider());
        log.info("Kênh EMAIL gửi qua {}", emailService.getClass().getSimpleName());
    }

    static EmailService pick(List<EmailService> candidates, String provider) {
        Class<? extends EmailService> wanted = switch (String.valueOf(provider).trim().toUpperCase()) {
            case "GRAPH" -> GraphEmailServiceImpl.class;
            case "SMTP" -> EmailServiceImpl.class;
            default -> throw new IllegalStateException(
                    "notify.mail.provider='" + provider + "' không hợp lệ — chỉ nhận GRAPH hoặc SMTP");
        };
        return candidates.stream()
                .filter(wanted::isInstance)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("notify.mail.provider=" + provider
                        + " nhưng không có bean " + wanted.getSimpleName()
                        + " (GRAPH cần mail-graph.tenant-id, SMTP cần spring.mail.host)"));
    }

    @Override
    public String channelCode() {
        return CHANNEL;
    }

    @Override
    public SendOutcome send(SendContext ctx) {
        String to = ctx.getRecipient();
        if (!StringUtils.hasText(to) || !to.matches(EMAIL_PATTERN)) {
            return SendOutcome.noAddress("Không phải địa chỉ email: '" + to
                    + "' (recipientType=" + ctx.getRecipientType() + "). Bên phát sự kiện phải truyền"
                    + " recipientType=EMAIL kèm địa chỉ thật.");
        }
        // Graph từ chối mail không có subject (EmailService.validate cũng chặn). Template kênh EMAIL
        // để trống TITLE_TEMPLATE là lỗi cấu hình, nói rõ ở đây thì người sửa biết sửa chỗ nào.
        if (!StringUtils.hasText(ctx.getTitle())) {
            return SendOutcome.failed("Template kênh EMAIL thiếu TITLE_TEMPLATE — email không có tiêu đề"
                    + " thì không gửi được");
        }

        EmailMessage message = EmailMessage.builder()
                .to(List.of(to))
                .subject(ctx.getTitle())
                .body(ctx.getBody())
                .html(CONTENT_TYPE_HTML.equalsIgnoreCase(ctx.getContentType()))
                .build();
        try {
            emailService.send(message);
            return SendOutcome.sent();
        } catch (RuntimeException ex) {
            // Thiếu MAIL_GRAPH_CLIENT_SECRET nổ ở ĐÂY, không nổ lúc khởi động (bean tạo được,
            // chỉ acquireToken() mới lỗi). Nên thông báo đầu tiên gửi thất bại là dấu hiệu.
            log.error("Gửi email tới {} lỗi: {}", to, ex.getMessage());
            // Lỗi SMTP/Graph lúc gửi (mạng, máy chủ thư tạm từ chối, token) — coi là tạm thời; sai cấu
            // hình hẳn thì hết lượt gửi lại vẫn FAILED với đúng lý do.
            return SendOutcome.failedTransient(ex.getMessage());
        }
    }
}
