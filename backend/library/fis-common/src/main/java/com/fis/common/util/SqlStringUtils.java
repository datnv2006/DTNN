package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.text.Normalizer;
import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlStringUtils {
    
    /**
     * Default ESCAPE character for LIKE clauses.
     * Use in SQL/JPQL as:  ... LIKE ? ESCAPE '\'
     */
    public static final char DEFAULT_ESCAPE = '\\';
    
    // region Null / Empty
    
    /**
     * Convert object to string; return defaultValue if inputObject is null or an empty CharSequence.
     *
     * @param inputObject  any object (may be null)
     * @param defaultValue value to return when null/empty
     * @return string representation or defaultValue
     */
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
    
    /**
     * Return {@code value} if non-null; otherwise {@code defaultValue}.
     */
    public static <T> T coalesce(T value, T defaultValue) {
        if (value != null) {
            return value;
        }
        return defaultValue;
    }
    
    /**
     * Return null if {@code s} is null or only whitespace; otherwise return trimmed string.
     */
    public static String nullIfBlank(String s) {
        if (s == null) {
            return null;
        }
        if (s.trim().isEmpty()) {
            return null;
        }
        return s.trim();
    }
    
    /**
     * Trim input; return null if result is empty.
     */
    public static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return null;
        }
        return t;
    }
    
    /**
     * Return empty string if {@code s} is null; otherwise {@code s}.
     */
    public static String nullToEmpty(String s) {
        if (s == null) {
            return "";
        }
        return s;
    }
    
    // endregion
    
    // region SQL LIKE
    
    /**
     * Modes for LIKE pattern generation.
     */
    public enum LikeMode {CONTAINS, STARTS_WITH, ENDS_WITH, EXACT}
    
    /**
     * Build an UPPER-case LIKE pattern (escapes %, _ and escape char).
     * Return "%" if input is blank and {@code allowAllWhenEmpty} is true; otherwise return null.
     *
     * @param content           raw user input
     * @param mode              contains/starts/ends/exact
     * @param allowAllWhenEmpty true =&gt; blank becomes "%"
     * @param escape            escape char (use {@link #DEFAULT_ESCAPE})
     */
    public static String buildLike(String content, LikeMode mode, boolean allowAllWhenEmpty, char escape) {
        if (content == null || content.trim().isEmpty()) {
            if (allowAllWhenEmpty) {
                return "%";
            } else {
                return null;
            }
        }
        
        String upper = content.toUpperCase();
        String escaped = escapeForLike(upper, escape);
        return switch (Objects.requireNonNull(mode)) {
            case CONTAINS -> "%" + escaped + "%";
            case STARTS_WITH -> escaped + "%";
            case ENDS_WITH -> "%" + escaped;
            case EXACT -> escaped;
        };
    }
    
    /**
     * Escape %, _, and the escape char itself for use in a LIKE pattern.
     */
    public static String escapeForLike(String s, char escape) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        
        // Order matters: escape the escape char first to avoid double-processing.
        String esc = String.valueOf(escape);
        return s.replace(esc, esc + esc)
                .replace("%", esc + "%")
                .replace("_", esc + "_");
    }
    
    /**
     * Shorthand: UPPER(CONTAINS) with default escape; blank -&gt; "%".
     */
    public static String toUpperLikeContains(String content) {
        return buildLike(content, LikeMode.CONTAINS, true, DEFAULT_ESCAPE);
    }
    
    /**
     * Shorthand: UPPER(ENDS_WITH) with default escape; blank -&gt; "%".
     */
    public static String toUpperEndWithString(String content) {
        return buildLike(content, LikeMode.ENDS_WITH, true, DEFAULT_ESCAPE);
    }
    
    /**
     * Shorthand: UPPER(STARTS_WITH) with default escape; blank -&gt; "%".
     */
    public static String toUpperStartWithString(String content) {
        return buildLike(content, LikeMode.STARTS_WITH, true, DEFAULT_ESCAPE);
    }
    
    /**
     * Provide JPQL/SQL ESCAPE clause snippet for the given escape char.
     * Example output: {@code " escape '\\'"}
     */
    public static String jpaEscapeClause(char escape) {
        return " escape '" + escape + "'";
    }
    
    // endregion
    
    // region Text
    
    /**
     * Null-safe, case-insensitive equality.
     */
    public static boolean safeEqualsIgnoreCase(String a, String b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return a.equalsIgnoreCase(b);
    }
    
    /**
     * Collapse consecutive whitespace to single spaces and trim ends.
     */
    public static String normalizeWhitespace(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return "";
        }
        return t.replaceAll("\\s+", " ");
    }
    
    /**
     * Remove accents/diacritics (e.g., "Điện" -&gt; "Dien") for ASCII-only matching.
     * Useful when DB collation ignores accents inconsistently.
     */
    public static String removeAccents(String s) {
        if (s == null) {
            return null;
        }
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD);
        return norm.replaceAll("\\p{M}+", "");
    }
    
    // endregion
}
