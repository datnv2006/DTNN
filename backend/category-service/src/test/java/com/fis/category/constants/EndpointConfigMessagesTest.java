package com.fis.category.constants;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nạp ĐÚNG file {@code messages*.properties} như {@code MessageConfig} của production.
 *
 * <p>Test service mock {@code MessageHelper} nên không bắt được: gõ sai key, thiếu key ở một ngôn
 * ngữ (production bật {@code useCodeAsDefaultMessage} → toast hiện nguyên tên key), hoặc sai định
 * dạng tham số {0}/{1}.</p>
 *
 * @since 07/10/2026
 */
class EndpointConfigMessagesTest {

    private static final Locale VI = Locale.forLanguageTag("vi");
    private static final Locale EN = Locale.ENGLISH;

    /** Mọi key màn Cấu hình API mới dùng ở backend (validate độ dài / khoảng giá trị / lưu lỗi). */
    private static final List<String> KEYS = List.of(
            "endpointConfig.validation.maxLength",
            "endpointConfig.validation.retry.range",
            "endpointConfig.validation.cacheTtl.range",
            "endpointConfig.validation.active.invalid",
            "endpointConfig.save.failed",
            "endpointConfig.field.code", "endpointConfig.field.name", "endpointConfig.field.baseUrl",
            "endpointConfig.field.path", "endpointConfig.field.contentType",
            "endpointConfig.field.filePartName", "endpointConfig.field.authType",
            "endpointConfig.field.authUsername", "endpointConfig.field.apiKeyHeader",
            "endpointConfig.field.credential", "endpointConfig.field.valueField",
            "endpointConfig.field.labelField");

    private final ReloadableResourceBundleMessageSource messages = source();

    private static ReloadableResourceBundleMessageSource source() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:messages/messages");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setUseCodeAsDefaultMessage(true);
        // Cố ý KHÔNG fallback sang locale hệ thống: máy chạy test khác nhau không được đổi kết quả.
        source.setFallbackToSystemLocale(false);
        return source;
    }

    @Test
    @DisplayName("Mọi key đều có ở cả tiếng Việt lẫn tiếng Anh (thiếu là toast hiện tên key)")
    void everyKeyExistsInBothLanguages() {
        for (String key : KEYS) {
            assertThat(messages.getMessage(key, null, VI)).as("vi: %s", key).isNotEqualTo(key);
            assertThat(messages.getMessage(key, null, EN)).as("en: %s", key).isNotEqualTo(key);
        }
    }

    @Test
    @DisplayName("Thông báo vượt độ dài ghép đúng nhãn trường + giới hạn, không chèn dấu phân cách hàng nghìn")
    void maxLengthMessageFormatsParameters() {
        String vi = messages.getMessage("endpointConfig.validation.maxLength",
                new Object[] { messages.getMessage("endpointConfig.field.baseUrl", null, VI), "1000" }, VI);

        assertThat(vi).isEqualTo("Địa chỉ gốc vượt quá độ dài cho phép: tối đa 1000 ký tự (chữ có dấu tính 2–3 ký tự).");
    }

    @Test
    @DisplayName("Câu báo lỗi lưu không chứa chi tiết kỹ thuật")
    void saveFailedIsGeneric() {
        String vi = messages.getMessage("endpointConfig.save.failed", null, VI);

        assertThat(vi)
                .startsWith("Không lưu được điểm kết nối")
                .doesNotContainIgnoringCase("ORA-")
                .doesNotContainIgnoringCase("insert");
    }

    @Test
    @DisplayName("Thông báo mã trống/trùng đúng câu tài liệu diem-ket-noi.md §5")
    void documentedMessagesUnchanged() {
        assertThat(messages.getMessage("endpointConfig.validation.code.required", null, VI))
                .isEqualTo("Chưa nhập mã điểm kết nối.");
        assertThat(messages.getMessage("endpointConfig.validation.code.duplicate", new Object[] { "API_X" }, VI))
                .isEqualTo("Mã \"API_X\" đã tồn tại.");
    }
}
