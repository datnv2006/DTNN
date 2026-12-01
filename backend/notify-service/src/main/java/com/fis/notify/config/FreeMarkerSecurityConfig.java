package com.fis.notify.config;

import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;

/**
 * Siết FreeMarker để chặn SSTI (Server-Side Template Injection).
 *
 * <p><b>Vì sao bắt buộc ở notify-service:</b> {@code NTF_TEMPLATE.BODY_TEMPLATE} và
 * {@code TITLE_TEMPLATE} là <b>nội dung người dùng nhập</b> từ màn cấu hình template, rồi được
 * render bằng FreeMarker. Mặc định {@code newBuiltinClassResolver} của FreeMarker là
 * {@code UNRESTRICTED_RESOLVER}, nên một template như:</p>
 *
 * <pre>{@code
 * <#assign x = "freemarker.template.utility.Execute"?new()>${x("whoami")}
 * }</pre>
 *
 * <p>sẽ <b>thực thi lệnh hệ điều hành</b> ngay trong container. {@code SAFER_RESOLVER} chặn đúng
 * {@code Execute}, {@code ObjectConstructor} và {@code freemarker.template.utility.JythonRuntime}.</p>
 *
 * <p>Áp lên chính bean {@code Configuration} dùng chung (do {@code FreeMarkerAutoConfiguration}
 * tạo, và {@code com.fis.common.freemarker.FreeMarkerRenderer} inject). Nhờ vậy nó siết luôn
 * template của {@code ITG_ENDPOINT} — vốn cũng là dữ liệu trong DB, cũng không nên tin.</p>
 *
 * <p>⚠️ Đây là {@code @Autowired} trên method của một {@code @Configuration} — cố ý, để sửa bean
 * đã có thay vì tạo bean thứ hai. Tạo {@code Configuration} riêng thì {@code FreeMarkerRenderer}
 * vẫn dùng bean cũ (chưa siết) và việc siết thành vô nghĩa.</p>
 */
@Slf4j
@org.springframework.context.annotation.Configuration
public class FreeMarkerSecurityConfig {

    @Autowired
    void hardenFreeMarker(Configuration freeMarkerConfiguration) {
        freeMarkerConfiguration.setNewBuiltinClassResolver(TemplateClassResolver.SAFER_RESOLVER);
        log.info("FreeMarker: newBuiltinClassResolver = SAFER_RESOLVER (chặn ?new() tới Execute/ObjectConstructor)");
    }
}
