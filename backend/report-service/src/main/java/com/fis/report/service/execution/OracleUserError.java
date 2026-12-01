package com.fis.report.service.execution;

import java.sql.SQLException;

/**
 * Lỗi nghiệp vụ do package báo cáo chủ động ném bằng {@code RAISE_APPLICATION_ERROR(-20000..-20999, '...')}
 * (vd "Vui lòng nhập Từ ngày và Đến ngày."). Oracle trả kèm tiền tố {@code ORA-20001: }, các dòng
 * {@code ORA-06512: at ...} và link tra lỗi — người dùng chỉ cần câu thông báo.
 */
final class OracleUserError {

    private static final int FIRST = 20000;
    private static final int LAST = 20999;

    private OracleUserError() {
    }

    /** Câu thông báo nếu chuỗi nguyên nhân có lỗi ứng dụng Oracle; ngược lại {@code null}. */
    static String messageOf(Throwable error) {
        for (Throwable cur = error; cur != null; cur = cur.getCause() == cur ? null : cur.getCause()) {
            if (cur instanceof SQLException sql && sql.getErrorCode() >= FIRST && sql.getErrorCode() <= LAST) {
                return firstLine(sql.getMessage(), sql.getErrorCode());
            }
        }
        return null;
    }

    private static String firstLine(String message, int code) {
        if (message == null) {
            return null;
        }
        String text = message.strip();
        String prefix = "ORA-" + code + ":";
        if (text.startsWith(prefix)) {
            text = text.substring(prefix.length()).strip();
        }
        int nextOra = text.indexOf("\nORA-");
        if (nextOra >= 0) {
            text = text.substring(0, nextOra);
        }
        int newline = text.indexOf('\n');
        return (newline >= 0 ? text.substring(0, newline) : text).strip();
    }
}
