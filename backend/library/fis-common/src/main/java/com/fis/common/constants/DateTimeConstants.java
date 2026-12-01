package com.fis.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DateTimeConstants {
    
    // ------------------------------------------------------------------------
    // Common date patterns
    // ------------------------------------------------------------------------
    
    /**
     * ISO 8601 date format (e.g., {@code 2025-09-26}).
     */
    public static final String FORMAT_DATE = "yyyy-MM-dd";
    
    /**
     * Date format with slashes (e.g., {@code 26/09/2025}).
     */
    public static final String FORMAT_DATE_SLASH = "dd/MM/yyyy";
    
    /**
     * Date format with dots (e.g., {@code 26.09.2025}).
     */
    public static final String FORMAT_DATE_DOT = "dd.MM.yyyy";
    
    /**
     * Month and year format (e.g., {@code Sep 2025}).
     */
    public static final String FORMAT_DATE_MONTH_YEAR = "MMM yyyy";
    
    /**
     * Year-first format with slashes (e.g., {@code 2025/09/26}).
     */
    public static final String FORMAT_DATE_YEAR_FIRST = "yyyy/MM/dd";
    
    // ------------------------------------------------------------------------
    // Common time patterns
    // ------------------------------------------------------------------------
    
    /**
     * 24-hour time format (e.g., {@code 15:45:30}).
     */
    public static final String FORMAT_TIME_24H = "HH:mm:ss";
    
    /**
     * 12-hour time format with AM/PM (e.g., {@code 03:45:30 PM}).
     */
    public static final String FORMAT_TIME_12H = "hh:mm:ss a";
    
    // ------------------------------------------------------------------------
    // Common date-time patterns
    // ------------------------------------------------------------------------
    
    /**
     * Date and time in 24-hour format (e.g., {@code 2025-09-26 15:45:30}).
     */
    public static final String FORMAT_DATE_TIME_24H = "yyyy-MM-dd HH:mm:ss";
    
    /**
     * Date and time in 12-hour format (e.g., {@code 2025-09-26 03:45:30 PM}).
     */
    public static final String FORMAT_DATE_TIME_12H = "yyyy-MM-dd hh:mm:ss a";
    
    /**
     * Date and time with slashes (e.g., {@code 26/09/2025 15:45:30}).
     */
    public static final String FORMAT_DATE_TIME_SLASH_24H = "dd/MM/yyyy HH:mm:ss";
    
    /**
     * Date and time with nanoseconds (e.g., {@code 26/09/2025 15:45:30.123456789}).
     */
    public static final String FORMAT_DATE_TIME_SLASH_NANO = "dd/MM/yyyy HH:mm:ss.SSSSSSSSS";
    
    /**
     * Oracle-specific 24-hour date-time format (e.g., {@code 26/09/2025 15:45:30}).
     */
    public static final String FORMAT_DATE_TIME_ORACLE = "dd/MM/yyyy HH24:MI:SS";
    
    // ------------------------------------------------------------------------
    // Compact date-time patterns
    // ------------------------------------------------------------------------
    
    /**
     * Compact date-time without separators (e.g., {@code 20250926154530}).
     */
    public static final String FORMAT_DATE_TIME_COMPACT = "yyyyMMddHHmmss";
    
    // ------------------------------------------------------------------------
    // ISO date-time patterns
    // ------------------------------------------------------------------------
    
    /**
     * ISO 8601 format without milliseconds or timezone (e.g., {@code 2025-09-26T15:45:30}).
     */
    public static final String FORMAT_DATE_TIME_ISO = "yyyy-MM-dd'T'HH:mm:ss";
    
    /**
     * ISO 8601 format with milliseconds and colon-separated timezone offset.
     * Example: {@code 2025-09-26T15:45:30.123+07:00}
     */
    public static final String FORMAT_DATE_TIME_ISO_WITH_TZ_COLON = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX";
    
    /**
     * ISO 8601 format with milliseconds and numeric timezone offset without colon.
     * Example: {@code 2025-09-26T15:45:30.123+0700}
     */
    public static final String FORMAT_DATE_TIME_ISO_WITH_TZ_NO_COLON = "yyyy-MM-dd'T'HH:mm:ss.SSSZ";

    public static final String ISO_LOCAL_DATE_TIME = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";
}
