package com.fis.notify.service;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fis.common.freemarker.TemplateRenderException;
import com.fis.integration.template.TemplateService;

import lombok.RequiredArgsConstructor;

/**
 * Ra đường dẫn mở màn của MỘT kênh: {@code NotifyRequest.links[kênh]} → render
 * {@code NTF_TEMPLATE.LINK_TEMPLATE} → {@code null}; rồi lọc qua {@link NotifyLinkPolicy}.
 *
 * <p>Dùng chung cho engine gửi và màn xem trước template — lệch hai bên là người soạn thấy một link,
 * người nhận bấm ra link khác (cùng lý do màn xem trước render giống hệt engine).
 *
 * <p><b>Không bao giờ ném.</b> Link là phần PHỤ: template link vỡ hay link sai luật thì thông báo vẫn
 * gửi, chỉ không bấm mở được. Khác hẳn tiêu đề/nội dung vỡ — ở đó KHÔNG gửi, vì gửi rác cho người
 * nhận thật tệ hơn không gửi.
 *
 * @since 2026-10-12
 */
@Component
@RequiredArgsConstructor
public class NotifyLinkResolver {

    private final TemplateService templateService;
    private final NotifyLinkPolicy policy;

    /**
     * @param rendered link trước khi lọc (để màn xem trước hiện cho người soạn thấy), có thể null
     * @param link     link được lưu/gửi; null = không có hoặc bị bỏ
     * @param error    lý do bị bỏ, đọc được; null = không có lỗi
     */
    public record Result(String rendered, String link, String error) {
        static final Result NONE = new Result(null, null, null);
    }

    /** Độ dài tối đa của link sai luật khi in vào lỗi/log — link đến từ đối tác, không in nguyên. */
    private static final int MAX_ECHO = 200;

    public Result resolve(String channel, Map<String, ?> overrides, String linkTemplate,
                          Map<String, Object> model) {
        String rendered = override(overrides, channel);
        if (!StringUtils.hasText(rendered)) {
            if (!StringUtils.hasText(linkTemplate)) {
                return Result.NONE;
            }
            try {
                // Render text (KHÔNG escape HTML): link không phải HTML, escape làm `&` thành `&amp;`.
                rendered = templateService.renderStrict(linkTemplate, model);
            } catch (TemplateRenderException ex) {
                return new Result(null, null, "Template đường dẫn lỗi: " + ex.getMessage());
            }
        }
        String link = policy.sanitize(channel, rendered);
        if (link == null && StringUtils.hasText(rendered)) {
            return new Result(rendered, null, "Đường dẫn '" + echo(rendered) + "' sai luật kênh " + channel
                    + " (WEB/MOBILE: chỉ đường dẫn tương đối '/...')");
        }
        return new Result(rendered, link, null);
    }

    /** {@code links[kênh]}, khoá so không phân biệt hoa thường; giá trị không phải chuỗi ⇒ coi như không có. */
    private static String override(Map<String, ?> overrides, String channel) {
        if (overrides == null || channel == null) {
            return null;
        }
        for (Map.Entry<String, ?> e : overrides.entrySet()) {
            if (e.getKey() != null && e.getKey().trim().equalsIgnoreCase(channel)) {
                return e.getValue() instanceof String v ? v : null;
            }
        }
        return null;
    }

    /** Thay ký tự điều khiển (chặn giả dòng log) và cắt ngắn trước khi in. */
    private static String echo(String raw) {
        String safe = raw.replaceAll("\\p{Cntrl}", "?");
        return safe.length() <= MAX_ECHO ? safe : safe.substring(0, MAX_ECHO) + "…";
    }
}
