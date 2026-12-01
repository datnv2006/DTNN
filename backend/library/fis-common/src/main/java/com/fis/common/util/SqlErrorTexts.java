package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chuỗi hiển thị cho lỗi CSDL: mã lỗi, câu SQL rút gọn một dòng, dòng đầu của message. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlErrorTexts {

    private static final Pattern ORA_CODE = Pattern.compile("ORA-\\d{5}");

    /**
     * Mã lỗi: {@code ORA-03113} lấy từ message của Oracle; driver khác thì {@code ERR-<vendorCode>}
     * hoặc {@code SQLSTATE-<state>}.
     */
    public static String codeOf(SQLException ex) {
        Matcher m = ORA_CODE.matcher(String.valueOf(ex.getMessage()));
        if (m.find()) {
            return m.group();
        }
        if (ex.getErrorCode() != 0) {
            return "ERR-" + ex.getErrorCode();
        }
        return ex.getSQLState() != null ? "SQLSTATE-" + ex.getSQLState() : "DB_ERROR";
    }

    /** Gộp khoảng trắng/xuống dòng thành 1 dòng, cắt còn {@code max} ký tự (thêm "…"). */
    public static String abbreviate(String s, int max) {
        if (s == null) {
            return null;
        }
        // cắt trước rồi mới gộp khoảng trắng: tham số CLOB vài MB không phải quét regex cả chuỗi
        String head = s.length() > max * 2 ? s.substring(0, max * 2) : s;
        String oneLine = head.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max && head.length() == s.length() ? oneLine
                : oneLine.substring(0, Math.min(max, oneLine.length())) + "…";
    }

    public static String firstLine(String message) {
        if (message == null) {
            return null;
        }
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }
}
