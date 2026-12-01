package com.fis.report.utils;

import com.fis.core.util.CoreUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Người đang đăng nhập, cho các lớp của màn Báo cáo chất lượng — DÙNG CHUNG cho mọi báo cáo chất lượng.
 *
 * <p>Mọi lớp {@code ReportQuality*} lấy tên đăng nhập qua hàm này thay vì gọi thẳng
 * {@code CoreUtils.getUsername()}, để chỗ "lấy người dùng bằng cách nào" chỉ nằm ở một nơi.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReportQualityCurrentUser {

    /** Tên đăng nhập của người đang gọi; {@code null} khi không xác định được. */
    public static String username() {
        // report-service bắt xác thực (2026-10-28) nên CoreUtils.getUsername() luôn có giá trị; khi lùi khẩn cấp
        // REPORT_REQUIRE_AUTH=false thì OptionalJwtFilter đặt người dùng vào SecurityContext.
        return CoreUtils.getUsername();
    }
}
