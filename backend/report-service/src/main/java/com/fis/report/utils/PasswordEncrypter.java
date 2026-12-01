package com.fis.report.utils;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Mã hóa/giải mã password kết nối DB của báo cáo.
 *
 * <p><b>Mã hóa luôn dùng AES-256-GCM</b>, IV 12 byte ngẫu nhiên cho từng giá trị, kết quả dạng
 * {@code v2:} + base64(iv || ciphertext+tag). Khóa AES = SHA-256 của {@code report.key-encrypt}
 * (khóa cấu hình là bí mật ngẫu nhiên ≥ 24 ký tự, không phải mật khẩu người dùng nhập nên không cần KDF chậm).</p>
 *
 * <p><b>Giải mã</b>: chỉ nhận tiền tố {@code v2:}. Nhánh đọc dòng cũ DESede đã gỡ 2026-10-05 sau khi mã hoá lại
 * dòng cuối cùng trên DB DEV (script {@code Reenc.java} lưu ở repo tài liệu DTNN:
 * {@code plans/reports/scan-code-261004-2238-sonar/reencrypt-report-connection});
 * môi trường khác còn dòng không có tiền tố thì phải chạy script đó trước khi deploy bản này.</p>
 */
@Component
public class PasswordEncrypter {

    static final String PREFIX = "v2:";
    private static final int MIN_KEY_LENGTH = 24;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec aesKey;
    private final SecureRandom random = new SecureRandom();

    public PasswordEncrypter(@Value("${report.key-encrypt}") String strKey) {
        if (strKey == null || strKey.trim().length() < MIN_KEY_LENGTH) {
            throw new IllegalArgumentException("report.key-encrypt phải có tối thiểu 24 ký tự");
        }
        try {
            byte[] material = MessageDigest.getInstance("SHA-256").digest(strKey.getBytes(StandardCharsets.UTF_8));
            this.aesKey = new SecretKeySpec(material, "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không dựng được khóa AES", e);
        }
    }

    /** @return chuỗi {@code v2:...}; null/rỗng trả nguyên. */
    public String encrypt(String plain) {
        if (plain == null || plain.isEmpty()) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] enc = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = ByteBuffer.allocate(iv.length + enc.length).put(iv).put(enc).array();
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Mã hóa password thất bại", e);
        }
    }

    public String decrypt(String encrypted) {
        if (encrypted == null || encrypted.isEmpty()) {
            return encrypted;
        }
        if (!encrypted.startsWith(PREFIX)) {
            throw new IllegalStateException("Password không ở định dạng " + PREFIX
                    + " (bản mã DESede cũ không còn được hỗ trợ — chạy script mã hoá lại)");
        }
        try {
            byte[] in = Base64.getDecoder().decode(encrypted.substring(PREFIX.length()));
            if (in.length <= IV_BYTES) {
                throw new IllegalArgumentException("Dữ liệu mã hóa quá ngắn");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
            return new String(cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Giải mã password thất bại", e);
        }
    }

    /** {@code true} nếu giá trị đã ở định dạng mới — dùng cho bước mã hóa lại hàng loạt. */
    public static boolean isCurrentFormat(String encrypted) {
        return encrypted != null && encrypted.startsWith(PREFIX);
    }
}
