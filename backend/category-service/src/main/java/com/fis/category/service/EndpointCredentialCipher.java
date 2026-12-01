package com.fis.category.service;

import com.fis.core.util.EncryptionUtils;
import com.fis.core.util.VersionedStringEncryptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Mã hoá bí mật xác thực của điểm kết nối trước khi ghi {@code ITG_ENDPOINT.CREDENTIAL_ENC}.
 *
 * <p>Định dạng lưu: {@code ENC(v2:<base64>)} — đúng dạng mà {@code EncryptionSecretResolver}
 * (fis-integration) giải lúc gọi bên thứ 3 ({@code AuthApplier}) và lúc kiểm chữ ký callback
 * ({@code DocExtSignCallbackService}). Thuật toán: Jasypt PBEWITHHMACSHA512ANDAES_256 của
 * {@link EncryptionUtils#DEFAULT_ENCRYPTOR}, khoá {@code MASTER_PASSWORD} ở env — cùng khoá với
 * các giá trị {@code ENC(...)} trong cấu hình, nên mọi service đọc ITG_ENDPOINT giải được.
 *
 * <p>Chỉ có chiều mã hoá: bí mật đi một chiều (diem-ket-noi.md §4.3), category-service không bao
 * giờ cần đọc lại. Dòng cũ còn plaintext vẫn chạy vì resolver coi chuỗi không bọc {@code ENC(...)}
 * là plaintext.
 *
 * <p>Bọc thành bean (không gọi thẳng {@link EncryptionUtils}) để unit test thay được bộ mã hoá —
 * {@link EncryptionUtils} đọc khoá lúc nạp lớp, môi trường test không có {@code MASTER_PASSWORD}.
 *
 * @since 2026-10-27
 */
@Component
public class EndpointCredentialCipher {

    static final String ENC_PREFIX = "ENC(";
    static final String ENC_SUFFIX = ")";

    private final UnaryOperator<String> encryptor;

    @Autowired
    public EndpointCredentialCipher() {
        this(EncryptionUtils::encrypt);
    }

    /**
     * Cho test thay bộ mã hoá (Spring dùng constructor không tham số). Hàm truyền vào phải trả kết
     * quả mang tiền tố {@code v2:} như {@link EncryptionUtils#encrypt(String)} /
     * {@link VersionedStringEncryptor}.
     */
    public EndpointCredentialCipher(UnaryOperator<String> encryptor) {
        this.encryptor = Objects.requireNonNull(encryptor, "encryptor");
    }

    /**
     * @param plain bí mật người khai nhập
     * @return {@code ENC(v2:...)}; giá trị đã ở dạng {@code ENC(v2:...)} được giữ nguyên (không mã
     *         hoá chồng — resolver chỉ bóc một lớp); rỗng → {@code null}
     */
    public String encrypt(String plain) {
        if (plain == null || plain.isBlank()) {
            return null;
        }
        if (isEncrypted(plain)) {
            return plain.trim();
        }
        return ENC_PREFIX + encryptor.apply(plain) + ENC_SUFFIX;
    }

    /** Đã là bản mã đúng dạng resolver đọc ({@code ENC(v2:...)}) hay chưa. */
    public static boolean isEncrypted(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        return trimmed.startsWith(ENC_PREFIX + VersionedStringEncryptor.V2_PREFIX)
                && trimmed.endsWith(ENC_SUFFIX);
    }
}
