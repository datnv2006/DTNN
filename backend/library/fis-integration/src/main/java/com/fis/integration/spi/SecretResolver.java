package com.fis.integration.spi;

/**
 * SPI phân giải secret (mật khẩu/token/API key) của bên thứ 3 từ giá trị lưu trong cấu hình.
 *
 * <p>Mặc định library cung cấp {@code EncryptionSecretResolver} (giải mã Jasypt AES-256).
 * Service tiêu thụ có thể override bằng một bean {@link SecretResolver} khác (vd đọc từ vault).</p>
 *
 * @author system
 * @since 2026-07-16
 */
public interface SecretResolver {

    /**
     * Phân giải giá trị secret về dạng plaintext dùng để gọi.
     *
     * @param stored giá trị lưu trong cấu hình (có thể là {@code ENC(...)} hoặc plaintext)
     * @return plaintext, hoặc {@code null} nếu đầu vào rỗng
     */
    String resolve(String stored);
}
