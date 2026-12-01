package com.fis.notify.sender;

import java.util.Map;

import com.fis.notify.entity.NtfTemplate;

import lombok.Builder;
import lombok.Getter;

/**
 * Mọi thứ một bộ gửi cần, ĐÃ render xong.
 *
 * <p><b>Render xảy ra TRƯỚC khi vào bộ gửi</b>, không phải trong: cùng một nội dung gửi cho N
 * người nhận thì render 1 lần; và template vỡ phải chặn được trước khi có bất kỳ lượt gửi nào đi
 * ra, không thể để người thứ nhất nhận rác rồi mới phát hiện.
 *
 * <p>Bất biến — bộ gửi không sửa gì trong này.
 *
 * @since 2026-09-10
 */
@Getter
@Builder
public class SendContext {

    /** Một địa chỉ/định danh: email, số điện thoại, hoặc username. */
    private final String recipient;

    /** USERNAME / USERCODE / PHONE / EMAIL — cách hiểu {@link #recipient}. */
    private final String recipientType;

    /** Tiêu đề đã render. Kênh SMS bỏ qua trường này. */
    private final String title;

    /** Nội dung đã render. */
    private final String body;

    /** HTML hoặc TEXT — theo {@code NTF_TEMPLATE.CONTENT_TYPE}. */
    private final String contentType;

    /** Template đã dùng: bộ gửi cần {@code senderCode} và {@code retryNumber} từ đây. */
    private final NtfTemplate template;

    /** Biến đã dùng để render — SMS truyền tiếp sang ITG_ENDPOINT làm {@code ${input.*}}. */
    private final Map<String, Object> variables;

    /** Dữ liệu bên phát sự kiện gửi kèm ({@code NotifyRequest.extra}), chuyển tiếp nguyên trạng. */
    private final Map<String, Object> extra;

    /**
     * Đường dẫn mở màn nghiệp vụ, đã render + đã qua {@code NotifyLinkPolicy} cho đúng kênh này.
     * {@code null} = không có. WEB: đã ghép {@code BASE_URL} của app WEB (nếu có), đẩy theo SSE.
     * MOBILE: vẫn là đường dẫn TƯƠNG ĐỐI — {@code MobileNotifySender} ghép {@code BASE_URL} theo app của
     * từng máy rồi đặt vào {@code data.link} của FCM.
     */
    private final String link;

    /** Nối về nghiệp vụ gốc, ghi vào log gửi. */
    private final String correlationId;
}
