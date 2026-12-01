package com.fis.notify.service;

import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Luật đường dẫn mở màn nghiệp vụ của một thông báo — <b>một chỗ duy nhất</b> quyết link nào được lưu.
 *
 * <p>Link đến từ template do người cấu hình gõ và từ {@code NotifyRequest.links} do bên phát sự kiện
 * (kể cả phân hệ đối tác) truyền vào, rồi FE dùng để điều hướng ⇒ phải lọc như dữ liệu không tin cậy.
 * FE kiểm lại lần nữa, nhưng không được dựa vào đó.
 *
 * <ul>
 *   <li><b>WEB và MOBILE</b>: chỉ đường dẫn TƯƠNG ĐỐI ({@code /...}) — domain/scheme theo môi trường và
 *       theo app nằm ở {@code NTF_CLIENT_APP.BASE_URL}, ghép lúc gửi, nên template giống nhau ở mọi môi
 *       trường. Chặn {@code //evil.com} (trình duyệt hiểu là host khác), {@code http(s)://},
 *       {@code javascript:}, {@code dtnn://} — bên phát sự kiện không được chọn host/scheme.</li>
 *   <li>Kênh khác (EMAIL/SMS): không lưu — link nằm trong {@code BODY_TEMPLATE}.</li>
 * </ul>
 *
 * @since 2026-10-12
 */
@Component
public class NotifyLinkPolicy {

    /** Khớp {@code NTF_TEMPLATE.LINK_TEMPLATE VARCHAR2(1000)}. */
    static final int MAX_LENGTH = 1000;

    /**
     * Ký tự ≤ 0x20 (điều khiển, khoảng trắng), 0x7f..0x9f và dấu gạch ngược: trình duyệt bỏ/đổi chúng khi
     * parse URL (vd tab hoặc gạch ngược chen giữa hai '/' thành {@code //evil.com}).
     */
    private static boolean forbiddenChar(int c) {
        return c <= 0x20 || (c >= 0x7f && c <= 0x9f) || c == '\\';
    }

    /**
     * @return link đã trim nếu hợp lệ cho kênh, {@code null} nếu rỗng hoặc sai luật — bên gọi tự log
     */
    public String sanitize(String channel, String raw) {
        if (!StringUtils.hasText(raw) || channel == null) {
            return null;
        }
        String link = raw.trim();
        if (link.length() > MAX_LENGTH || link.chars().anyMatch(NotifyLinkPolicy::forbiddenChar)) {
            return null;
        }
        return switch (channel.toUpperCase(Locale.ROOT)) {
            case "WEB", "MOBILE" -> link.startsWith("/") && !link.startsWith("//") ? link : null;
            default -> null;
        };
    }
}
