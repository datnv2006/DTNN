package com.fis.common.util;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fis.common.constants.DateTimeConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.text.ParseException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DateTimeUtils {
    
    private static final DateTimeFormatter DATE_FORMATTER = createDateTimeFormatter(DateTimeConstants.FORMAT_DATE_SLASH);
    private static final DateTimeFormatter DATE_TIME_FORMATTER = createDateTimeFormatter(DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H);
    
    /**
     * Converts a LocalDate to a String using the default pattern.
     *
     * @param localDate the LocalDate to convert
     * @return the formatted date as a String, or null if the input localDate is null
     */
    public static String format(LocalDate localDate) {
        return format(localDate, null);
    }
    
    /**
     * Converts a LocalDate to a String using the given pattern.
     *
     * @param localDate the LocalDate to convert
     * @param pattern   the date pattern to use, or null to use the default pattern
     * @return the formatted date as a String, or null if the input localDate is null
     */
    public static String format(LocalDate localDate, String pattern) {
        if (localDate == null) {
            return null;
        }
        DateTimeFormatter formatter = getDateFormatter(pattern);
        return localDate.format(formatter);
    }
    
    /**
     * Converts a LocalDateTime to a String using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param localDateTime the LocalDateTime to convert
     * @return the formatted date-time as a String, or null if the input localDateTime is null
     */
    public static String format(LocalDateTime localDateTime) {
        return format(localDateTime, null);
    }
    
    /**
     * Converts a LocalDateTime to a String using the given pattern.
     *
     * @param localDateTime the LocalDateTime to convert
     * @param pattern       the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the formatted date-time as a String, or null if the input localDateTime is null
     */
    public static String format(LocalDateTime localDateTime, String pattern) {
        if (localDateTime == null) {
            return null;
        }
        DateTimeFormatter formatter = getDateTimeFormatter(pattern);
        return localDateTime.format(formatter);
    }
    
    /**
     * Converts an Instant to a String using the given pattern.
     *
     * @param instant the Instant to convert
     * @param pattern the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the formatted date-time as a String, or null if the input instant is null
     */
    public static String format(Instant instant, String pattern) {
        if (instant == null) {
            return null;
        }
        DateTimeFormatter formatter = getDateTimeFormatter(pattern).withZone(ZoneId.systemDefault());
        return formatter.format(instant);
    }
    
    /**
     * Converts a Date to a String using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param date the Date to convert
     * @return the formatted date as a String, or null if the input date is null
     */
    public static String format(java.util.Date date) {
        return format(date, null);
    }
    
    /**
     * Converts a Date to a String using the given pattern.
     *
     * @param date    the Date to convert
     * @param pattern the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the formatted date as a String, or null if the input date is null
     */
    public static String format(java.util.Date date, String pattern) {
        if (date == null) {
            return null;
        }
        java.text.SimpleDateFormat sdf = createSimpleDateFormat(pattern);
        return sdf.format(date);
    }
    
    /**
     * Converts a millisecond timestamp to LocalDate.
     *
     * @param millis the millisecond timestamp to convert
     * @return the converted LocalDate object, or null if the input is null
     */
    public static LocalDate toLocalDate(Long millis) {
        ZonedDateTime zonedDateTime = toZonedDateTime(millis);
        return (zonedDateTime != null) ? zonedDateTime.toLocalDate() : null;
    }
    
    /**
     * Converts a Date to LocalDate.
     *
     * @param date the Date to convert
     * @return the converted LocalDate object, or null if the input is null
     */
    public static LocalDate toLocalDate(java.util.Date date) {
        ZonedDateTime zonedDateTime = toZonedDateTime(date);
        return (zonedDateTime != null) ? zonedDateTime.toLocalDate() : null;
    }
    
    /**
     * Converts a String to LocalDate using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_SLASH}.
     *
     * @param dateString the date string to convert
     * @return the LocalDate parsed from the string, or null if the input dateString is null or empty
     */
    public static LocalDate toLocalDate(String dateString) {
        return toLocalDate(dateString, null);
    }
    
    /**
     * Converts a String to LocalDate using the given pattern.
     *
     * @param dateString the date string to convert
     * @param pattern    the date pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_SLASH}
     * @return the LocalDate parsed from the string, or null if the input dateString is null or empty
     */
    public static LocalDate toLocalDate(String dateString, String pattern) {
        if (ValidationUtils.isNullOrEmpty(dateString)) {
            return null;
        }
        DateTimeFormatter formatter = getDateFormatter(pattern);
        return LocalDate.parse(dateString, formatter);
    }
    
    /**
     * Converts a millisecond timestamp to LocalDateTime.
     *
     * @param millis the millisecond timestamp to convert
     * @return the converted LocalDateTime object, or null if the input is null
     */
    public static LocalDateTime toLocalDateTime(Long millis) {
        ZonedDateTime zonedDateTime = toZonedDateTime(millis);
        return (zonedDateTime != null) ? zonedDateTime.toLocalDateTime() : null;
    }
    
    /**
     * Converts a Date to LocalDateTime.
     *
     * @param date the Date to convert
     * @return the converted LocalDateTime object, or null if the input is null
     */
    public static LocalDateTime toLocalDateTime(java.util.Date date) {
        ZonedDateTime zonedDateTime = toZonedDateTime(date);
        return (zonedDateTime != null) ? zonedDateTime.toLocalDateTime() : null;
    }
    
    /**
     * Converts a String to LocalDateTime using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param dateTimeString the date-time string to convert
     * @return the LocalDateTime parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static LocalDateTime toLocalDateTime(String dateTimeString) {
        return toLocalDateTime(dateTimeString, null);
    }
    
    /**
     * Converts a String to LocalDateTime using the given pattern.
     *
     * @param dateTimeString the date-time string to convert
     * @param pattern        the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the LocalDateTime parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static LocalDateTime toLocalDateTime(String dateTimeString, String pattern) {
        if (ValidationUtils.isNullOrEmpty(dateTimeString)) {
            return null;
        }
        DateTimeFormatter formatter = getDateTimeFormatter(pattern);
        return LocalDateTime.parse(dateTimeString, formatter);
    }
    
    /**
     * Converts a LocalDate to Date.
     *
     * @param localDate the LocalDate to convert
     * @return the converted Date object, or null if the input is null
     */
    public static java.util.Date toDate(LocalDate localDate) {
        Instant instant = toInstant(localDate);
        return (instant != null) ? java.util.Date.from(instant) : null;
    }
    
    /**
     * Converts a LocalDateTime to Date.
     *
     * @param localDateTime the LocalDateTime to convert
     * @return the converted Date object, or null if the input is null
     */
    public static java.util.Date toDate(LocalDateTime localDateTime) {
        Instant instant = toInstant(localDateTime);
        return (instant != null) ? java.util.Date.from(instant) : null;
    }
    
    /**
     * Converts a String to Date using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param dateString the date string to convert
     * @return the Date parsed from the string, or null if the input dateString is null or empty
     * @throws IllegalArgumentException if the input pattern is invalid or parsing fails
     */
    public static java.util.Date toDate(String dateString) {
        return toDate(dateString, null);
    }
    
    /**
     * Converts a String to Date using the given pattern.
     *
     * @param dateString the date string to convert
     * @param pattern    the date pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the Date parsed from the string, or null if the input dateString is null or empty
     * @throws IllegalArgumentException if the input pattern is invalid or parsing fails
     */
    public static java.util.Date toDate(String dateString, String pattern) {
        if (ValidationUtils.isNullOrEmpty(dateString)) {
            return null;
        }
        
        java.text.SimpleDateFormat sdf = createSimpleDateFormat(pattern);
        try {
            return sdf.parse(dateString);
        } catch (ParseException e) {
            throw new IllegalArgumentException("Invalid date string or pattern: " + e.getMessage(), e);
        }
    }
    
    /**
     * Converts a LocalDate to Instant.
     *
     * @param localDate the LocalDate to convert
     * @return the converted Instant object, or null if the input is null
     */
    public static Instant toInstant(LocalDate localDate) {
        if (localDate == null) {
            return null;
        }
        return localDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
    }
    
    /**
     * Converts a LocalDateTime to Instant.
     *
     * @param localDateTime the LocalDateTime to convert
     * @return the converted Instant object, or null if the input is null
     */
    public static Instant toInstant(LocalDateTime localDateTime) {
        if (localDateTime == null) {
            return null;
        }
        return localDateTime.atZone(ZoneId.systemDefault()).toInstant();
    }
    
    /**
     * Converts a Date to Instant.
     *
     * @param date the Date to convert
     * @return the converted Instant object, or null if the input is null
     */
    public static Instant toInstant(java.util.Date date) {
        if (date == null) {
            return null;
        }
        return date.toInstant();
    }
    
    /**
     * Converts a millisecond timestamp to Instant.
     *
     * @param millis the millisecond timestamp to convert
     * @return the converted Instant object, or null if the input is null
     */
    public static Instant toInstant(Long millis) {
        if (millis == null) {
            return null;
        }
        return Instant.ofEpochMilli(millis);
    }
    
    /**
     * Converts a String to Instant using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param dateTimeString the date-time string to convert
     * @return the Instant parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static Instant toInstant(String dateTimeString) {
        return toInstant(dateTimeString, null);
    }
    
    /**
     * Converts a String to Instant using the given pattern.
     *
     * @param dateTimeString the date-time string to convert
     * @param pattern        the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the Instant parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static Instant toInstant(String dateTimeString, String pattern) {
        if (ValidationUtils.isNullOrEmpty(dateTimeString)) {
            return null;
        }
        LocalDateTime localDateTime = toLocalDateTime(dateTimeString, pattern);
        return (localDateTime != null) ? localDateTime.atZone(ZoneId.systemDefault()).toInstant() : null;
    }
    
    /**
     * Converts a LocalDate to milliseconds since the epoch.
     *
     * @param localDate the LocalDate to convert
     * @return the milliseconds since the epoch
     * @throws IllegalArgumentException if the input localDate is null
     */
    public static long toMillis(LocalDate localDate) {
        if (localDate == null) {
            throw new IllegalArgumentException("LocalDate cannot be null");
        }
        return toInstant(localDate).toEpochMilli();
    }
    
    /**
     * Converts a LocalDateTime to milliseconds since the epoch.
     *
     * @param localDateTime the LocalDateTime to convert
     * @return the milliseconds since the epoch
     * @throws IllegalArgumentException if the input localDateTime is null
     */
    public static long toMillis(LocalDateTime localDateTime) {
        if (localDateTime == null) {
            throw new IllegalArgumentException("LocalDateTime cannot be null");
        }
        return toInstant(localDateTime).toEpochMilli();
    }
    
    /**
     * Converts a Date to milliseconds since the epoch.
     *
     * @param date the Date to convert
     * @return the milliseconds since the epoch
     * @throws IllegalArgumentException if the input date is null
     */
    public static long toMillis(java.util.Date date) {
        if (date == null) {
            throw new IllegalArgumentException("Date cannot be null");
        }
        return date.getTime();
    }
    
    /**
     * Converts a Date to ZonedDateTime.
     *
     * @param date the Date to convert
     * @return the converted ZonedDateTime object, or null if the input is null
     */
    public static ZonedDateTime toZonedDateTime(java.util.Date date) {
        Instant instant = toInstant(date);
        return toZonedDateTime(instant);
    }
    
    /**
     * Converts a LocalDate to ZonedDateTime at the start of the day in the system's default time zone.
     *
     * @param localDate the LocalDate to convert
     * @return the ZonedDateTime at the start of the day, or null if the input localDate is null
     */
    public static ZonedDateTime toZonedDateTime(LocalDate localDate) {
        if (localDate == null) {
            return null;
        }
        return localDate.atStartOfDay(ZoneId.systemDefault());
    }
    
    /**
     * Converts a LocalDateTime to ZonedDateTime in the system's default time zone.
     *
     * @param localDateTime the LocalDateTime to convert
     * @return the ZonedDateTime, or null if the input localDateTime is null
     */
    public static ZonedDateTime toZonedDateTime(LocalDateTime localDateTime) {
        if (localDateTime == null) {
            return null;
        }
        return localDateTime.atZone(ZoneId.systemDefault());
    }
    
    /**
     * Converts a millisecond timestamp to ZonedDateTime.
     *
     * @param millis the millisecond timestamp to convert
     * @return the converted ZonedDateTime object, or null if the input is null
     */
    public static ZonedDateTime toZonedDateTime(Long millis) {
        Instant instant = toInstant(millis);
        return toZonedDateTime(instant);
    }
    
    /**
     * Converts an Instant to ZonedDateTime using the system's default time zone.
     *
     * @param instant the Instant to convert
     * @return the converted ZonedDateTime object, or null if the input is null
     */
    public static ZonedDateTime toZonedDateTime(Instant instant) {
        if (instant == null) {
            return null;
        }
        return instant.atZone(ZoneId.systemDefault());
    }
    
    /**
     * Converts a String to ZonedDateTime using the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}.
     *
     * @param dateTimeString the date-time string to convert
     * @return the ZonedDateTime parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static ZonedDateTime toZonedDateTime(String dateTimeString) {
        return toZonedDateTime(dateTimeString, null);
    }
    
    /**
     * Converts a String to ZonedDateTime using the given pattern.
     *
     * @param dateTimeString the date-time string to convert
     * @param pattern        the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return the ZonedDateTime parsed from the string, or null if the input dateTimeString is null or empty
     */
    public static ZonedDateTime toZonedDateTime(String dateTimeString, String pattern) {
        if (ValidationUtils.isNullOrEmpty(dateTimeString)) {
            return null;
        }
        DateTimeFormatter formatter = getDateTimeFormatter(pattern);
        return ZonedDateTime.parse(dateTimeString, formatter);
    }
    
    /**
     * Creates a DateTimeFormatter that is case-insensitive and uses the default system zone.
     *
     * @param pattern the date-time pattern string
     * @return a configured DateTimeFormatter
     */
    public static DateTimeFormatter createDateTimeFormatter(String pattern) {
        if (ValidationUtils.isNullOrEmpty(pattern)) {
            throw new IllegalArgumentException("Pattern must not be null or empty.");
        }
        
        return new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern(pattern)
                .toFormatter()
                .withZone(ZoneId.systemDefault());
    }
    
    /**
     * Gets a DateTimeFormatter (not including time) based on the given pattern.
     *
     * @param pattern the date pattern to use, or null to use the default formatter
     * @return the DateTimeFormatter object
     */
    public static DateTimeFormatter getDateFormatter(String pattern) {
        if (ValidationUtils.isNullOrEmpty(pattern)) {
            return DATE_FORMATTER;
        }
        return createDateTimeFormatter(pattern);
    }
    
    /**
     * Gets a DateTimeFormatter (including time) based on the given pattern.
     *
     * @param pattern the date pattern to use, or null to use the default formatter
     * @return the DateTimeFormatter object
     */
    public static DateTimeFormatter getDateTimeFormatter(String pattern) {
        if (ValidationUtils.isNullOrEmpty(pattern)) {
            return DATE_TIME_FORMATTER;
        }
        return createDateTimeFormatter(pattern);
    }
    
    /**
     * Creates a SimpleDateFormat object based on the given pattern.
     *
     * @param pattern the date-time pattern to use, or null to use the default pattern {@value com.fis.common.constants.DateTimeConstants#FORMAT_DATE_TIME_SLASH_24H}
     * @return a SimpleDateFormat object configured with the provided or default pattern
     */
    public static java.text.SimpleDateFormat createSimpleDateFormat(String pattern) {
        if (ValidationUtils.isNullOrEmpty(pattern)) {
            pattern = DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H;
        }
        return new java.text.SimpleDateFormat(pattern);
    }
    
    /**
     * Creates a configured JavaTimeModule with the given date and datetime formats.
     *
     * @param localDateFormat     the format for LocalDate (e.g., "yyyy-MM-dd")
     * @param localDateTimeFormat the format for LocalDateTime (e.g., "yyyy-MM-dd HH:mm:ss")
     * @return a configured JavaTimeModule instance
     */
    public static JavaTimeModule createJavaTimeModule(String localDateFormat, String localDateTimeFormat) {
        JavaTimeModule javaTimeModule = new JavaTimeModule();
        
        // Date format configurations
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern(localDateFormat);
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern(localDateTimeFormat);
        
        // Configure LocalDate serializer and deserializer
        javaTimeModule.addSerializer(LocalDate.class, new LocalDateSerializer(dateFormatter));
        javaTimeModule.addDeserializer(LocalDate.class, new LocalDateDeserializer(dateFormatter));
        
        // Configure LocalDateTime serializer and deserializer
        javaTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(dateTimeFormatter));
        javaTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(dateTimeFormatter));
        
        // Configure Instant serializer with timezone GMT+7
        javaTimeModule.addSerializer(Instant.class, new InstantWithTimezoneSerializer(dateTimeFormatter));
        javaTimeModule.addDeserializer(Instant.class, new InstantWithTimezoneDeserializer(dateTimeFormatter));
        
        return javaTimeModule;
    }
    
    /**
     * Custom Instant serializer that converts UTC to system timezone (GMT+7)
     */
    private static class InstantWithTimezoneSerializer extends JsonSerializer<Instant> {
        private final DateTimeFormatter formatter;
        
        public InstantWithTimezoneSerializer(DateTimeFormatter formatter) {
            this.formatter = formatter;
        }
        
        @Override
        public void serialize(Instant instant, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            if (instant == null) {
                gen.writeNull();
            } else {
                // Convert UTC Instant to system timezone
                ZoneId systemZone = ZoneId.systemDefault();
                ZonedDateTime zonedDateTime = instant.atZone(systemZone);
                gen.writeString(zonedDateTime.format(formatter));
            }
        }
    }
    
    /**
     * Custom Instant deserializer that converts from system timezone to UTC
     */
    private static class InstantWithTimezoneDeserializer extends JsonDeserializer<Instant> {
        private final DateTimeFormatter formatter;
        
        public InstantWithTimezoneDeserializer(DateTimeFormatter formatter) {
            this.formatter = formatter;
        }
        
        @Override
        public Instant deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String dateTimeString = p.getText();
            if (dateTimeString == null || dateTimeString.isEmpty()) {
                return null;
            }
            
            try {
                // Try parsing as ISO-8601 Instant format first
                return Instant.parse(dateTimeString);
            } catch (Exception e) {
                // Parse as LocalDateTime and convert to Instant using system timezone
                ZoneId systemZone = ZoneId.systemDefault();
                LocalDateTime localDateTime = LocalDateTime.parse(dateTimeString, formatter);
                return localDateTime.atZone(systemZone).toInstant();
            }
        }
    }
}
