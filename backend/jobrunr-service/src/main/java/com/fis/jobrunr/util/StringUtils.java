package com.fis.jobrunr.util;

/**
 * Utility class cho xử lý String
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
public class StringUtils {

    private StringUtils() {
    }

    /**
     * Trả về defaultValue nếu value là null hoặc empty
     */
    public static String defaultIfNull(String value, String defaultValue) {
        return (value == null || value.trim().isEmpty()) ? defaultValue : value;
    }

    /**
     * Kiểm tra string có empty không (null hoặc empty string)
     */
    public static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * Kiểm tra string có không empty không
     */
    public static boolean isNotEmpty(String value) {
        return !isEmpty(value);
    }

    /**
     * Trim string an toàn (không throw exception nếu null)
     */
    public static String safeTrim(String value) {
        return value == null ? null : value.trim();
    }

    /**
     * Cắt string về độ dài tối đa
     */
    public static String truncate(String value, int maxLength) {
        if (isEmpty(value) || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    public static String nvl(Object inputObject, String defaultValue) {
        if (inputObject == null) {
            return defaultValue;
        }

        String s = inputObject.toString();
        if (s.isEmpty()) {
            return defaultValue;
        }
        return s;
    }
}
