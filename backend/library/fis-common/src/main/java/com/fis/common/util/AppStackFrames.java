package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Tìm "dòng chết" của code nghiệp vụ trong stack: khung {@code com.fis.*} đầu tiên, bỏ proxy {@code $$SpringCGLIB}
 * và các tầng hạ tầng dùng chung (handler, logging, security, phân quyền dữ liệu, bọc JDBC).
 * Kết quả dạng {@code DocFieldOptionService.containsSqlOption:169}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AppStackFrames {

    private static final String APP_PREFIX = "com.fis.";

    private static final String[] INFRA_PACKAGES = {
            "com.fis.common.", "com.fis.core.handler.", "com.fis.core.http.", "com.fis.logging.",
            "com.fis.security.", "com.fis.datapermission.", "com.fis.data.jdbc."
    };

    /** Khung ứng dụng đầu tiên trong {@code stack}; không có thì {@code null}. */
    public static String firstAppFrame(StackTraceElement[] stack) {
        if (stack == null) {
            return null;
        }
        for (StackTraceElement e : stack) {
            if (isAppFrame(e.getClassName())) {
                return format(e);
            }
        }
        return null;
    }

    public static boolean isAppFrame(String className) {
        if (className == null || !className.startsWith(APP_PREFIX) || className.contains("$$")) {
            return false;
        }
        for (String p : INFRA_PACKAGES) {
            if (className.startsWith(p)) {
                return false;
            }
        }
        return true;
    }

    public static String format(StackTraceElement e) {
        String cls = e.getClassName();
        return cls.substring(cls.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
    }
}
