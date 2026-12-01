package com.fis.category.service;

import com.fis.category.constants.EndpointConfigConstants;
import com.fis.core.util.EncryptionUtils;
import com.fis.core.util.EnvironmentUtils;
import com.fis.integration.spi.impl.EncryptionSecretResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * PM-637 — bí mật điểm kết nối ghi xuống ITG_ENDPOINT.CREDENTIAL_ENC dạng {@code ENC(v2:...)} và
 * đọc lại được bằng {@link EncryptionSecretResolver} (đường gọi bên thứ 3 của fis-integration).
 *
 * <p>Test round-trip thật cần {@code MASTER_PASSWORD} (env hoặc {@code .env}); thiếu thì bỏ qua,
 * chạy: {@code MASTER_PASSWORD=bat-ky ./gradlew :category-service:test --tests EndpointCredentialCipherTest}.
 */
class EndpointCredentialCipherTest {

    private final EndpointCredentialCipher fakeCipher =
            new EndpointCredentialCipher(message -> "v2:" + new StringBuilder(message).reverse());

    @Test
    @DisplayName("Khoá thật: mã hoá ra ENC(v2:...), không chứa bản rõ, EncryptionSecretResolver giải lại đúng")
    void roundTripWithRealResolver() {
        assumeTrue(EnvironmentUtils.getEnv("MASTER_PASSWORD") != null, "Thiếu MASTER_PASSWORD");
        EndpointCredentialCipher cipher = new EndpointCredentialCipher();

        String stored = cipher.encrypt("abc123");

        assertThat(stored).startsWith("ENC(v2:").endsWith(")").doesNotContain("abc123");
        assertThat(new EncryptionSecretResolver().resolve(stored)).isEqualTo("abc123");
        // Salt/IV ngẫu nhiên: cùng bí mật mã 2 lần ra 2 bản mã khác nhau.
        assertThat(cipher.encrypt("abc123")).isNotEqualTo(stored);
        // Dùng đúng bộ mã hoá mặc định của dự án (AES-256, tiền tố v2:).
        assertThat(stored.substring(4, stored.length() - 1)).startsWith("v2:");
        assertThat(EncryptionUtils.decrypt(stored.substring(4, stored.length() - 1))).isEqualTo("abc123");
    }

    @Test
    @DisplayName("Khoá thật: bản rõ tối đa MAX_CREDENTIAL_PLAIN byte cho bản mã vừa cột 2000 byte")
    void maxPlainFitsColumn() {
        assumeTrue(EnvironmentUtils.getEnv("MASTER_PASSWORD") != null, "Thiếu MASTER_PASSWORD");
        String stored = new EndpointCredentialCipher()
                .encrypt("x".repeat(EndpointConfigConstants.MAX_CREDENTIAL_PLAIN));

        assertThat(stored.getBytes(StandardCharsets.UTF_8))
                .hasSizeLessThanOrEqualTo(EndpointConfigConstants.MAX_CREDENTIAL);
    }

    @Test
    @DisplayName("Tương thích ngược: dòng cũ còn plaintext vẫn được resolver trả nguyên văn")
    void legacyPlaintextStillReadable() {
        assertThat(EndpointCredentialCipher.isEncrypted("abc123")).isFalse();
        assertThat(new EncryptionSecretResolver().resolve("abc123")).isEqualTo("abc123");
    }

    @Test
    @DisplayName("Bọc kết quả bộ mã hoá trong ENC(...)")
    void wrapsInEnc() {
        assertThat(fakeCipher.encrypt("abc123")).isEqualTo("ENC(v2:321cba)");
    }

    @Test
    @DisplayName("Đã ở dạng ENC(v2:...) thì giữ nguyên, không mã hoá chồng")
    void alreadyEncryptedKept() {
        assertThat(fakeCipher.encrypt(" ENC(v2:xyz) ")).isEqualTo("ENC(v2:xyz)");
        assertThat(EndpointCredentialCipher.isEncrypted("ENC(v2:xyz)")).isTrue();
        // ENC(...) không có v2: không phải dạng cipher này sinh ra → vẫn mã hoá.
        assertThat(EndpointCredentialCipher.isEncrypted("ENC(xyz)")).isFalse();
    }

    @Test
    @DisplayName("Rỗng/trắng → null")
    void blankToNull() {
        assertThat(fakeCipher.encrypt(null)).isNull();
        assertThat(fakeCipher.encrypt("  ")).isNull();
    }
}
