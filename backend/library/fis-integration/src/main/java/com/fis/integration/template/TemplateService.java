package com.fis.integration.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.freemarker.FreeMarkerRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dựng URL / body / header ĐỘNG từ template (FreeMarker) + dữ liệu đầu vào.
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TemplateService {

    private final FreeMarkerRenderer renderer;
    private final ObjectMapper objectMapper;

    /**
     * Render một template chuỗi (URL/body) với model {@code {"input": ...}}.
     *
     * @return chuỗi đã render; rỗng nếu source rỗng
     */
    public String render(String source, Map<String, Object> model) {
        if (source == null || source.isBlank()) {
            return "";
        }
        return renderer.renderText(source, model);
    }

    /**
     * Như {@link #render} nhưng NÉM lỗi thay vì trả lại chuỗi template gốc.
     *
     * <p>Dùng cho nơi phải BIẾT template có vỡ hay không — màn xem trước, và engine gửi thông báo.
     * {@link #render} nuốt lỗi (ghi log ERROR rồi trả chuỗi gốc), nên gọi nó ở 2 chỗ đó thì:
     * người soạn gõ thiếu {@code </#if>} vẫn thấy "render xong", còn lúc gửi thật thì thông báo đi
     * ra kèm {@code ${...}} chưa thay mà không ai biết.
     *
     * <p>Giữ {@link #render} nguyên hành vi cũ: đường gọi endpoint bên thứ 3 của
     * {@code IntegrationServiceImpl} đang dựa vào nó, thà gửi thứ gì đó còn hơn làm vỡ lượt tích hợp.
     *
     * @param source template chuỗi
     * @param model  model FreeMarker
     * @return chuỗi đã render; rỗng nếu source rỗng
     * @throws com.fis.common.freemarker.TemplateRenderException khi template lỗi
     */
    public String renderStrict(String source, Map<String, Object> model) {
        if (source == null || source.isBlank()) {
            return "";
        }
        return renderer.renderTextStrict(source, model);
    }

    /**
     * Như {@link #renderStrict} nhưng <b>tự escape HTML mọi giá trị nội suy</b>
     * ({@code ${...}}), giữ nguyên phần markup của chính template.
     *
     * <p><b>BẮT BUỘC dùng cho template có {@code CONTENT_TYPE='HTML'}.</b> {@link #renderStrict}
     * không escape gì: một biến chứa {@code <script>} hay {@code "><img onerror=...>} sẽ được
     * chèn vào email dưới dạng HTML sống. Biến của thông báo đến từ nghiệp vụ và từ body của
     * {@code POST /notification/send} — không phải nguồn tin cậy.
     *
     * <p>Escape ở tầng template (FreeMarker {@code ftlh}) chứ không escape tay ở nơi gọi: chỉ
     * FreeMarker biết chỗ nào là nội suy và chỗ nào là markup của template.
     *
     * @param source template chuỗi
     * @param model  model FreeMarker
     * @return chuỗi đã render, giá trị nội suy đã escape; rỗng nếu source rỗng
     * @throws com.fis.common.freemarker.TemplateRenderException khi template lỗi
     */
    public String renderHtmlStrict(String source, Map<String, Object> model) {
        if (source == null || source.isBlank()) {
            return "";
        }
        return renderer.renderHtmlStrict(source, model);
    }

    /**
     * Render template header (JSON) rồi parse thành map header động.
     *
     * @param headerTemplate template dạng JSON, vd {@code {"X-Api-Key":"${input.apiKey}"}}
     * @param model          model FreeMarker
     * @return map header (rỗng nếu template rỗng)
     */
    public Map<String, String> renderHeaders(String headerTemplate, Map<String, Object> model) {
        if (headerTemplate == null || headerTemplate.isBlank()) {
            return Collections.emptyMap();
        }
        String json = renderer.renderText(headerTemplate, model);
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> raw = objectMapper.readValue(json, Map.class);
            Map<String, String> headers = LinkedHashMap.newLinkedHashMap(raw.size());
            raw.forEach((k, v) -> {
                if (v != null) {
                    headers.put(k, String.valueOf(v));
                }
            });
            return headers;
        } catch (Exception ex) {
            log.error("Header template không parse được thành JSON: {}", ex.getMessage());
            return Collections.emptyMap();
        }
    }
}
