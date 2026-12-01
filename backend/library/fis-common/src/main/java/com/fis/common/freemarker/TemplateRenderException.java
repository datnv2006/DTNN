package com.fis.common.freemarker;

/**
 * Template FreeMarker render không được: sai cú pháp, thiếu biến, hoặc bị
 * {@code TemplateClassResolver} chặn ({@code ?new()} tới class không cho phép).
 *
 * <p>CHỈ được ném từ {@code FreeMarkerRenderer.renderTextStrict} / {@code renderHtmlStrict}.
 * Hai method không-strict ({@code renderText} / {@code renderHtml}) vẫn nuốt lỗi và trả về chuỗi
 * gốc như trước — đổi hành vi của chúng là đổi cách {@code fis-integration} gọi endpoint thật.
 *
 * <p>Là {@code RuntimeException} chứ không phải checked: nơi gọi phần lớn là tầng service, bắt
 * hay không là quyết định của từng màn. Màn xem trước bắt để hiện dòng lỗi nhẹ; engine gửi thông
 * báo thì KHÔNG nên bắt — template vỡ mà vẫn gửi là gửi rác cho người nhận.
 *
 * @author system
 * @since 2026-09-09
 */
public class TemplateRenderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TemplateRenderException(String message, Throwable cause) {
        super(message, cause);
    }
}
