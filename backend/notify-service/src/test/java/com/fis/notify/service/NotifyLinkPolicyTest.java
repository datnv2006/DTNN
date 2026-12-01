package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Link đến từ đối tác rồi FE dùng để điều hướng ⇒ mọi dạng lọt lưới đều là lỗ hổng (open redirect,
 * {@code javascript:}). Từ 13/10 WEB và MOBILE cùng luật: chỉ đường dẫn tương đối, domain/scheme do app
 * ({@code NTF_CLIENT_APP.BASE_URL}) quyết.
 */
class NotifyLinkPolicyTest {

    private final NotifyLinkPolicy policy = new NotifyLinkPolicy();

    @ParameterizedTest
    @ValueSource(strings = {"WEB", "web", "MOBILE", "mobile"})
    @DisplayName("WEB và MOBILE: đường dẫn tương đối được giữ nguyên (trim), kể cả query string")
    void nhan_duong_dan_tuong_doi(String channel) {
        assertThat(policy.sanitize(channel, " /report/viewer/BC1?instanceId=5 "))
                .isEqualTo("/report/viewer/BC1?instanceId=5");
        assertThat(policy.sanitize(channel, "/document-dynamic/import/12")).isEqualTo("/document-dynamic/import/12");
    }

    @ParameterizedTest
    @ValueSource(strings = {"//evil.com/x", "/\\evil.com", "http://evil.com", "https://dtnn.vn/x", "javascript:alert(1)",
            "document-dynamic/1", "/a\nb", "dtnn://doc/1",
            "/\t/evil.com", "/ /evil.com", "/\u0085/evil.com", "/\u007f/x"})
    @DisplayName("Chặn host khác, scheme (cả deep link tuyệt đối), đường dẫn không bắt đầu '/', ký tự điều khiển")
    void chan_link_nguy_hiem(String raw) {
        assertThat(policy.sanitize("WEB", raw)).isNull();
        assertThat(policy.sanitize("MOBILE", raw)).isNull();
    }

    @Test
    @DisplayName("Kênh khác / rỗng / quá 1000 ký tự ⇒ null")
    void kenh_khac_rong_qua_dai() {
        assertThat(policy.sanitize("EMAIL", "/x")).isNull();
        assertThat(policy.sanitize(null, "/x")).isNull();
        assertThat(policy.sanitize("WEB", "  ")).isNull();
        assertThat(policy.sanitize("MOBILE", "/" + "a".repeat(NotifyLinkPolicy.MAX_LENGTH))).isNull();
    }
}
