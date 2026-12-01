package com.fis.notify.model.request;

import lombok.Data;

import java.util.Map;

/**
 * Yêu cầu xem trước nội dung template — dùng ở màn cấu hình, để người soạn thấy ngay kết quả
 * render mà không phải chờ có sự kiện thật.
 *
 * <p>Hai cách dùng:</p>
 * <ul>
 *   <li>Truyền {@link #templateId} → lấy title/body từ DB (xem template đã lưu).</li>
 *   <li>Truyền {@link #titleTemplate}/{@link #bodyTemplate} → render nội dung ĐANG SOẠN trong
 *       dialog, chưa lưu. Đây là cách màn hình dùng chính (debounce khi người dùng gõ).</li>
 * </ul>
 *
 * <p>{@link #variables} rỗng thì service lấy {@code SAMPLE_VARIABLES} của template làm mặc định.</p>
 */
@Data
public class TemplatePreviewRequest {

    /** Xem trước template đã lưu. Bỏ trống nếu truyền nội dung trực tiếp. */
    private Long templateId;

    /** Nội dung đang soạn — ưu tiên hơn {@link #templateId} nếu có. */
    private String titleTemplate;
    private String bodyTemplate;
    /** {@code LINK_TEMPLATE} đang soạn. */
    private String linkTemplate;
    /** Kênh đang chọn — luật đường dẫn theo kênh (xem {@code NotifyLinkPolicy}). */
    private String channelCode;

    /**
     * HTML hoặc TEXT — loại nội dung FE đang chọn trong dialog.
     *
     * <p>PHẢI gửi lên: nó quyết định có escape giá trị nội suy hay không. Thiếu nó thì màn xem
     * trước lấy theo bản đã lưu, và nếu cũng không có thì mặc định HTML (khớp engine gửi).
     * Lệch hai bên là người soạn thấy một thứ, người nhận nhận một thứ khác.
     */
    private String contentType;

    /** Biến render. Rỗng = dùng SAMPLE_VARIABLES của template. */
    private Map<String, Object> variables;
}
