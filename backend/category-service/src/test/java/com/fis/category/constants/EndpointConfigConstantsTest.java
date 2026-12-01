package com.fis.category.constants;

import com.fis.integration.entity.ItgEndpoint;
import jakarta.persistence.Column;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Giới hạn độ dài khai ở {@link EndpointConfigConstants} phải khớp {@code @Column(length)} của
 * {@link ItgEndpoint} (và DDL {@code VARCHAR2(n)}): lệch là service chặn sai ngưỡng — chặn quá chặt
 * thì người dùng không khai được, quá lỏng thì lỗi Oracle lại lộ ra toast.
 *
 * @since 07/10/2026
 */
class EndpointConfigConstantsTest {

    private static int columnLength(String field) throws NoSuchFieldException {
        Column column = ItgEndpoint.class.getDeclaredField(field).getAnnotation(Column.class);
        assertThat(column).as("@Column của %s", field).isNotNull();
        return column.length();
    }

    @Test
    @DisplayName("Giới hạn từng cột chữ khớp @Column(length) của ItgEndpoint")
    void limitsMatchEntityColumns() throws NoSuchFieldException {
        assertThat(columnLength("code")).isEqualTo(EndpointConfigConstants.MAX_CODE);
        assertThat(columnLength("name")).isEqualTo(EndpointConfigConstants.MAX_NAME);
        assertThat(columnLength("baseUrl")).isEqualTo(EndpointConfigConstants.MAX_BASE_URL);
        assertThat(columnLength("path")).isEqualTo(EndpointConfigConstants.MAX_PATH);
        assertThat(columnLength("contentType")).isEqualTo(EndpointConfigConstants.MAX_CONTENT_TYPE);
        assertThat(columnLength("filePartName")).isEqualTo(EndpointConfigConstants.MAX_FILE_PART_NAME);
        assertThat(columnLength("authType")).isEqualTo(EndpointConfigConstants.MAX_AUTH_TYPE);
        assertThat(columnLength("authUsername")).isEqualTo(EndpointConfigConstants.MAX_AUTH_USERNAME);
        assertThat(columnLength("apiKeyHeader")).isEqualTo(EndpointConfigConstants.MAX_API_KEY_HEADER);
        assertThat(columnLength("credentialEnc")).isEqualTo(EndpointConfigConstants.MAX_CREDENTIAL);
        assertThat(columnLength("valueField")).isEqualTo(EndpointConfigConstants.MAX_VALUE_FIELD);
        assertThat(columnLength("labelField")).isEqualTo(EndpointConfigConstants.MAX_LABEL_FIELD);
    }

    @Test
    @DisplayName("Khoảng số theo DDL: RETRY NUMBER(5), CACHE_TTL_SEC NUMBER(6)")
    void numericLimitsMatchDdl() {
        assertThat(EndpointConfigConstants.MAX_RETRY).isEqualTo(99_999);
        assertThat(EndpointConfigConstants.MAX_CACHE_TTL_SEC).isEqualTo(999_999);
    }
}
