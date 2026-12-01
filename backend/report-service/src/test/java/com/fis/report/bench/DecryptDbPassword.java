package com.fis.report.bench;

import com.fis.core.util.EncryptionUtils;

/**
 * Giải mã một chuỗi {@code ENC(...)} trong file cấu hình bằng ĐÚNG bộ mã hoá của ứng dụng
 * ({@code fis-core} {@code EncryptionUtils.SIMPLE_ENCRYPTOR}, khoá lấy từ {@code MASTER_PASSWORD}).
 *
 * <p>Dùng khi cần chạy script vận hành ngoài Spring (vd {@code Document/database/_sync_db.py}) —
 * script đó đọc thẳng {@code application.yml} nên gặp {@code ENC(...)} là đăng nhập Oracle hỏng.</p>
 *
 * <p>Chạy: {@code ./gradlew :report-service:decryptProp -Pargs="<chuoi-ben-trong-ENC>"}</p>
 *
 * <p><b>In ra mật khẩu dạng rõ</b> — chỉ chạy tại máy phát triển, đừng đưa output vào log/CI.</p>
 */
public final class DecryptDbPassword {

    private DecryptDbPassword() {
    }

    public static void main(String[] args) {
        if (args.length == 0 || args[0].isBlank()) {
            System.out.println("Thieu tham so. Vi du: -Pargs=\"KFt6Jmuyzl7ehA2PxE7+x++UHNXIGcFm\"");
            return;
        }
        for (String raw : args) {
            // Chấp nhận cả dạng đầy đủ ENC(...) lẫn phần lõi bên trong.
            String cipher = raw.startsWith("ENC(") && raw.endsWith(")")
                    ? raw.substring(4, raw.length() - 1)
                    : raw;
            System.out.println(EncryptionUtils.decrypt(cipher));
        }
    }
}
