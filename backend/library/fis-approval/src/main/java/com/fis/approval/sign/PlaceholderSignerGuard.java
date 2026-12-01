package com.fis.approval.sign;

import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;

/**
 * Chặn cài đặt ký TẠM lọt lên môi trường thật.
 *
 * <p>Mọi cài đặt ký hiện chưa gọi API ký của nhà cung cấp (chờ SA chốt). Chạy DEV thì chấp nhận được; chạy PROD thì
 * phải nổ chứ không được im lặng cho ra hồ sơ mang chữ ký giả. Đây là kiểu lỗi không ai phát hiện cho tới lúc có
 * tranh chấp.</p>
 *
 * <p><b>Ngoại lệ có chủ đích:</b> máy DEV 10.15.24.72 chạy profile {@code prod} (dùng chung docker-compose với môi
 * trường thật) nên cần {@code approval.sign.allow-placeholder=true}. Mặc định {@code false}.</p>
 */
@Slf4j
public final class PlaceholderSignerGuard {

    public static final String ALLOW_PROPERTY = "approval.sign.allow-placeholder";

    private static final List<String> FORBIDDEN = List.of("prod", "production", "uat");

    private PlaceholderSignerGuard() {
    }

    public static void check(Environment env, String signerName) {
        boolean allowed = env.getProperty(ALLOW_PROPERTY, Boolean.class, false);
        List<String> profiles = Arrays.asList(env.getActiveProfiles());
        for (String p : profiles) {
            if (FORBIDDEN.contains(p.toLowerCase()) && !allowed) {
                throw new IllegalStateException(signerName
                        + " chưa có cài đặt ký thật (chờ SA chốt API) — cấm chạy ở profile '" + p
                        + "' (đặt " + ALLOW_PROPERTY + "=true nếu đây là máy DEV)");
            }
        }
        log.warn("{}: đang dùng ruột ký TẠM, chưa gọi API ký số thật. Chỉ hợp lệ ở môi trường thử.",
                signerName);
    }
}
