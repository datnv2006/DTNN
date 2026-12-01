package com.fis.jobrunr.util;

import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Utility class cho xử lý DateTime
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Slf4j
public class DateTimeUtils {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private DateTimeUtils() {
    }

    /**
     * Convert string to Instant với format được chỉ định
     */
    public static Instant stringToInstant(String dateTimeString, String format) {
        try {
            if (dateTimeString == null || dateTimeString.trim().isEmpty()) {
                return Instant.now();
            }

            // Parse ISO-8601 first, then fall back to the supplied format.
            return parseInstant(dateTimeString, format);
        } catch (Exception e) {
            log.error("Error parsing datetime string: {} with format: {}", dateTimeString, format, e);
            return Instant.now(); // Fallback to current time
        }
    }

    private static Instant parseInstant(String dateTimeString, String format) {
        try {
            return Instant.parse(dateTimeString);
        } catch (DateTimeParseException e) {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
            LocalDateTime localDateTime = LocalDateTime.parse(dateTimeString, formatter);
            return localDateTime.atZone(DEFAULT_ZONE).toInstant();
        }
    }

    /**
     * Convert Instant to string với format được chỉ định
     */
    public static String instantToString(Instant instant, String format) {
        try {
            if (instant == null) {
                return null;
            }
            
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format)
                    .withZone(DEFAULT_ZONE);
            return formatter.format(instant);
        } catch (Exception e) {
            log.error("Error formatting instant: {} with format: {}", instant, format, e);
            return instant.toString(); // Fallback to ISO-8601
        }
    }

    /**
     * Lấy current timestamp
     */
    public static Instant now() {
        return Instant.now();
    }

    /**
     * Convert LocalDateTime to Instant
     */
    public static Instant localDateTimeToInstant(LocalDateTime localDateTime) {
        if (localDateTime == null) {
            return null;
        }
        return localDateTime.atZone(DEFAULT_ZONE).toInstant();
    }

    /**
     * Convert Instant to LocalDateTime
     */
    public static LocalDateTime instantToLocalDateTime(Instant instant) {
        if (instant == null) {
            return null;
        }
        return LocalDateTime.ofInstant(instant, DEFAULT_ZONE);
    }
}
