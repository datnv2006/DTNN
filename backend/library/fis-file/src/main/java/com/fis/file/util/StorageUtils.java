package com.fis.file.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StorageUtils {
    
    /**
     * Regex to remove leading slashes.
     */
    private static final Pattern LEADING_SLASHES = Pattern.compile("^/+");
    
    /**
     * Regex to collapse multiple slashes ("//") to a single slash.
     */
    private static final Pattern MULTI_SLASHES = Pattern.compile("/{2,}");
    
    // region Bucket
    
    /**
     * Resolve the bucket name.
     *
     * <p>Rules:
     * <ul>
     *   <li>If {@code bucket} is not blank → use it.</li>
     *   <li>Else if {@code defaultBucket} is not blank → use it.</li>
     *   <li>Else throw {@link IllegalStateException}.</li>
     * </ul>
     *
     * @param bucket        requested bucket (nullable/blank)
     * @param defaultBucket fallback bucket (nullable/blank)
     * @return resolved bucket name (never blank)
     * @throws IllegalStateException if both are blank
     */
    public static String resolveBucket(String bucket, String defaultBucket) {
        String b = StringUtils.hasText(bucket) ? bucket : defaultBucket;
        if (!StringUtils.hasText(b)) {
            throw new IllegalStateException("Bucket is required (none provided and no default configured).");
        }
        return b;
    }
    
    // endregion
    
    // region Object Key
    
    /**
     * Join base and relative into a normalized object key.
     *
     * <p>Steps:
     * <ul>
     *   <li>Normalize {@code base} using {@link #normalizeBase(String)}</li>
     *   <li>Normalize {@code relative} using {@link #normalizeRelative(String)}</li>
     *   <li>Concatenate the two parts</li>
     * </ul>
     *
     * @param base     base path (nullable/blank)
     * @param relative relative path (nullable)
     * @return normalized joined key (never null)
     */
    public static String baseJoin(String base, String relative) {
        String b = normalizeBase(base);
        String r = normalizeRelative(relative);
        return b + r;
    }
    
    /**
     * Normalize a base path.
     *
     * <p>Rules:
     * <ul>
     *   <li>{@code null} or blank → return empty string</li>
     *   <li>Remove leading slashes</li>
     *   <li>Collapse all multiple slashes ({@code //}) into a single slash</li>
     *   <li>Ensure trailing slash</li>
     * </ul>
     *
     * @param base base path (nullable/blank)
     * @return normalized base (never null)
     */
    public static String normalizeBase(String base) {
        if (base == null || base.isBlank()) {
            return "";
        }
        String b = collapseSlashes(stripLeadingSlashes(base));
        return b.endsWith("/") ? b : b + "/";
    }
    
    /**
     * Normalize a relative path.
     *
     * <p>Rules:
     * <ul>
     *   <li>{@code null} → return empty string</li>
     *   <li>Remove leading slashes</li>
     *   <li>Collapse all multiple slashes ({@code //}) into a single slash</li>
     * </ul>
     *
     * @param relative relative path (nullable)
     * @return normalized relative (never null)
     */
    public static String normalizeRelative(String relative) {
        if (relative == null) {
            return "";
        }
        return collapseSlashes(stripLeadingSlashes(relative));
    }
    
    /**
     * Normalize a full object key (already combined base + relative).
     *
     * <p>Rules:
     * <ul>
     *   <li>{@code null} or blank → return empty string</li>
     *   <li>Remove leading slashes</li>
     *   <li>Collapse all multiple slashes ({@code //}) into a single slash</li>
     * </ul>
     *
     * @param key object key (nullable/blank)
     * @return normalized key (never null)
     */
    public static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        return collapseSlashes(stripLeadingSlashes(key));
    }
    
    // endregion
    
    // region Internals
    
    /**
     * Remove all leading slashes from the given string.
     */
    private static String stripLeadingSlashes(String input) {
        return LEADING_SLASHES.matcher(input).replaceFirst("");
    }
    
    /**
     * Collapse multiple consecutive slashes into a single slash.
     */
    private static String collapseSlashes(String input) {
        return MULTI_SLASHES.matcher(input).replaceAll("/");
    }
    
    // endregion
}
