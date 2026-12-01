package com.fis.common.freemarker;

import freemarker.cache.StringTemplateLoader;
import freemarker.template.Configuration;
import freemarker.core.Environment;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.template.TemplateExceptionHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * Utility component for rendering FreeMarker templates from dynamic string sources.
 *
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FreeMarkerRenderer {
    
    private final Configuration cfg;
    private final StringTemplateLoader loader;
    
    /**
     * Renders a FreeMarker template as plain text.
     * <p>
     * This variant does not enable automatic HTML escaping.
     * </p>
     *
     * @param source the FreeMarker template string (e.g. {@code "Hello ${name}!"})
     * @param model  the data model to be merged into the template
     * @return the rendered output, or the original source if rendering fails
     */
    public String renderText(String source, Map<String, Object> model) {
        return render(source, model, "ftl");
    }
    
    /**
     * Renders a FreeMarker template as HTML.
     * <p>
     * The template is registered with the {@code .ftlh} extension, which activates
     * FreeMarker's built-in HTML escaping behavior.
     * </p>
     *
     * @param source the FreeMarker template string (e.g. {@code "<p>Hello ${name}</p>"})
     * @param model  the data model to be merged into the template
     * @return the rendered output, or the original source if rendering fails
     */
    public String renderHtml(String source, Map<String, Object> model) {
        return render(source, model, "ftlh");
    }
    
    /**
     * Renders a plain-text template and <b>throws</b> when the template is broken.
     *
     * <h2>Tại sao cần bản này (thêm 2026-09-09)</h2>
     * <p>{@link #renderText} và {@link #renderHtml} <b>nuốt mọi lỗi</b>: chúng ghi log ERROR rồi
     * trả về <i>chính chuỗi template gốc</i>. Với đường gọi endpoint của {@code fis-integration}
     * thì đó là lựa chọn có lý — thà gửi đi thứ gì đó còn hơn làm vỡ cả lượt tích hợp.
     *
     * <p>Nhưng có 2 tình huống mà nuốt lỗi là SAI HẲN:
     * <ol>
     *   <li><b>Màn xem trước template</b>: người soạn gõ thiếu {@code </#if>} sẽ nhận lại đúng
     *       chuỗi mình vừa gõ, không có lỗi nào — và tưởng là đã đúng. Đo thật trên DEV
     *       2026-09-09: {@code POST /notify-template/preview} với {@code <#if ten>chua dong if}
     *       trả HTTP 200, {@code body} = nguyên văn template, {@code error} = null, trong khi log
     *       service có hẳn dòng ERROR "You have an unclosed #if".</li>
     *   <li><b>Lúc gửi thông báo thật</b>: template vỡ thì thông báo đi ra với {@code ${...}} chưa
     *       thay hoặc thiếu nội dung, và không có gì báo cho ai.</li>
     * </ol>
     *
     * <p>Vì vậy: KHÔNG sửa hành vi của 2 method cũ (đang có caller thật trong
     * {@code fis-integration.TemplateService}), mà thêm cửa vào mới cho nơi nào CẦN biết lỗi.
     *
     * @param source template dạng chuỗi
     * @param model  model FreeMarker
     * @return kết quả render
     * @throws TemplateRenderException khi template sai cú pháp, thiếu biến, hoặc bị
     *                                 {@code TemplateClassResolver} chặn
     */
    public String renderTextStrict(String source, Map<String, Object> model) {
        return renderStrict(source, model, "ftl");
    }

    /**
     * Bản {@code strict} của {@link #renderHtml} — xem {@link #renderTextStrict} để biết vì sao.
     *
     * @param source template dạng chuỗi
     * @param model  model FreeMarker
     * @return kết quả render (có escape HTML)
     * @throws TemplateRenderException khi template lỗi
     */
    public String renderHtmlStrict(String source, Map<String, Object> model) {
        return renderStrict(source, model, "ftlh");
    }

    // region Internals
    
    private String render(String source, Map<String, Object> model, String ext) {
        if (source == null || source.isBlank()) {
            return source;
        }
        try {
            return doRender(source, model, ext);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return source;
        }
    }

    private String renderStrict(String source, Map<String, Object> model, String ext) {
        // Giữ NGUYÊN quy ước của bản không-strict: nguồn rỗng trả về chính nó, không coi là lỗi.
        // Template rỗng là chuyện bình thường (vd kênh SMS không có tiêu đề).
        if (source == null || source.isBlank()) {
            return source;
        }
        try {
            return doRenderRethrow(source, model, ext);
        } catch (Exception e) {
            // KHÔNG log ở đây: caller mới biết lỗi này đáng báo động hay chỉ là người dùng đang
            // gõ dở. Log cả hai nơi thì màn xem trước (gõ mỗi ký tự một lần gọi) làm ngập log.
            throw new TemplateRenderException(e.getMessage(), e);
        }
    }

    private String doRender(String source, Map<String, Object> model, String ext) throws IOException, TemplateException {
        String name = putTemplate(source, ext);
        try (StringWriter out = new StringWriter()) {
            Template t = cfg.getTemplate(name);
            t.process(model == null ? Map.of() : model, out);
            return out.toString();
        }
    }

    /**
     * Như {@link #doRender} nhưng ép {@code TemplateExceptionHandler.RETHROW_HANDLER} cho ĐÚNG
     * lượt render này.
     *
     * <h2>Vì sao không dùng thẳng {@code Template.process}</h2>
     * <p>{@code FreeMarkerConfig} của module này đặt cho bean {@code Configuration} dùng chung:
     * <pre>settings.put(TEMPLATE_EXCEPTION_HANDLER_KEY, "ignore");</pre>
     * {@code IGNORE_HANDLER} <b>nuốt lỗi lúc PROCESS</b> rồi cho render chạy tiếp. Nên nếu chỉ
     * gọi {@code t.process(...)} thì {@code renderStrict} chỉ ném được với lỗi lúc <b>PARSE</b>
     * (do {@code cfg.getTemplate} ném) — còn thiếu biến hay bị {@code TemplateClassResolver}
     * chặn thì vẫn im lặng.
     *
     * <p>Đo thật 2026-09-09: gửi {@code AAA<#assign x="...Execute"?new()>BBB${x("whoami")}CCC}
     * lên DEV nhận về {@code AAABBBCCC} — không exception nào, chỗ đáng lẽ lỗi thì rỗng.
     *
     * <p>{@code createProcessingEnvironment} cho phép đổi handler ở phạm vi MỘT lượt render, nên
     * không phải sửa bean dùng chung — {@code fis-integration} vẫn giữ nguyên hành vi "ignore"
     * cho đường gọi endpoint bên thứ 3.
     */
    private String doRenderRethrow(String source, Map<String, Object> model, String ext) throws IOException, TemplateException {
        String name = putTemplate(source, ext);
        try (StringWriter out = new StringWriter()) {
            Template t = cfg.getTemplate(name);
            Environment env = t.createProcessingEnvironment(model == null ? Map.of() : model, out);
            env.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
            // Thiếu biến: mặc định FreeMarker coi là lỗi (InvalidReferenceException) — chỉ bị
            // 'ignore' che đi. Đặt lại handler là nó lộ ra, không cần cấu hình gì thêm.
            env.process();
            return out.toString();
        }
    }

    private String putTemplate(String source, String ext) {
        String name = nameByContent(source, ext);
        loader.putTemplate(name, source);
        return name;
    }
    
    private String nameByContent(String content, String ext) {
        CRC32 crc = new CRC32();
        crc.update(content.getBytes());
        return "dyn/" + Long.toHexString(crc.getValue()) + "." + ext;
    }
    
    // endregion
}
