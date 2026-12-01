package com.fis.core.util;

import lombok.extern.slf4j.Slf4j;
import org.jasypt.encryption.StringEncryptor;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * {@link StringEncryptor} của jasypt-spring-boot có đánh phiên bản cho chuỗi {@code ENC(...)}.
 *
 * <ul>
 *   <li><b>Mã hoá</b>: luôn bằng bộ mạnh (PBEWITHHMACSHA512ANDAES_256), kết quả mang tiền tố
 *       {@value #V2_PREFIX} — trong yml là {@code ENC(v2:...)}.</li>
 *   <li><b>Giải mã</b>: có tiền tố {@value #V2_PREFIX} → bộ mạnh; không có → bộ cũ
 *       PBEWithMD5AndDES. Nhánh cũ chỉ còn để đọc các giá trị {@code ENC(...)} chưa mã hoá lại
 *       (biến CI/CD, {@code .env} trên server) và sẽ bỏ khi không còn giá trị cũ nào.</li>
 * </ul>
 *
 * <p>Phân nhánh theo tiền tố chứ KHÔNG thử bộ mạnh rồi lùi về bộ cũ khi lỗi: giải nhầm thuật
 * toán vẫn có xác suất qua được kiểm padding và trả về chuỗi rác mà không báo lỗi.</p>
 */
@Slf4j
public final class VersionedStringEncryptor implements StringEncryptor {

    /** Tiền tố đánh dấu chuỗi mã hoá bằng bộ mạnh. Base64 không chứa ':' nên không thể nhầm. */
    public static final String V2_PREFIX = "v2:";

    private final StringEncryptor current;
    private final StringEncryptor legacy;
    private final AtomicBoolean legacyWarned = new AtomicBoolean(false);

    public VersionedStringEncryptor(StringEncryptor current, StringEncryptor legacy) {
        this.current = Objects.requireNonNull(current, "current encryptor");
        this.legacy = Objects.requireNonNull(legacy, "legacy encryptor");
    }

    @Override
    public String encrypt(String message) {
        return V2_PREFIX + current.encrypt(message);
    }

    @Override
    public String decrypt(String encryptedMessage) {
        if (encryptedMessage != null && encryptedMessage.startsWith(V2_PREFIX)) {
            return current.decrypt(encryptedMessage.substring(V2_PREFIX.length()));
        }
        if (legacyWarned.compareAndSet(false, true)) {
            log.warn("Còn giá trị ENC(...) mã hoá bằng thuật toán cũ PBEWithMD5AndDES — "
                    + "hãy mã hoá lại sang dạng ENC({}...).", V2_PREFIX);
        }
        return legacy.decrypt(encryptedMessage);
    }
}
