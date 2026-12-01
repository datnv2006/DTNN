package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LoggingUtils {
    
    /**
     * Calculates the elapsed time in milliseconds from the given start time to the current time.
     *
     * @param startTime The start time in milliseconds (e.g., System.currentTimeMillis()).
     * @return The elapsed time in milliseconds.
     */
    public static long getElapsedMs(long startTime) {
        return System.currentTimeMillis() - startTime;
    }
    
    /**
     * Calculates the elapsed time in milliseconds between start time and end time.
     *
     * @param startTime The start time in milliseconds.
     * @param endTime   The end time in milliseconds.
     * @return The elapsed time in milliseconds.
     */
    public static long getElapsedMs(long startTime, long endTime) {
        return endTime - startTime;
    }
    
    /**
     * Calculates the elapsed time in milliseconds from the given start time to the current time.
     *
     * @param startTime the start time as a LocalDateTime
     * @return the elapsed time in milliseconds
     */
    public static long getElapsedMs(LocalDateTime startTime) {
        return getElapsedMs(startTime, LocalDateTime.now(ZoneId.systemDefault()));
    }
    
    /**
     * Calculates the elapsed time in milliseconds between two given times.
     *
     * @param startTime the start time as a LocalDateTime
     * @param endTime   the end time as a LocalDateTime
     * @return the elapsed time in milliseconds
     */
    public static long getElapsedMs(LocalDateTime startTime, LocalDateTime endTime) {
        ZoneId zone = ZoneId.systemDefault();
        return ChronoUnit.MILLIS.between(startTime.atZone(zone), endTime.atZone(zone));
    }
}
