package com.fis.file.util;

import com.fis.file.config.properties.FileStorageProperties;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.text.Normalizer;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * @author Phuc Vu Minh
 * @since 08/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FileUploadUtils {
    
    /**
     * Thread-safe cache: precomputed allow-lists per Upload config.
     * Key equality uses object identity by default (unless Upload overrides equals/hashCode).
     */
    private static final ConcurrentMap<FileStorageProperties.Upload, Precalc> PRECALC_CACHE = new ConcurrentHashMap<>();
    
    /**
     * Removes a cached entry, forcing recomputation on next access.
     *
     * @param up upload policy to invalidate (nullable tolerated)
     */
    public static void invalidateCache(FileStorageProperties.Upload up) {
        if (up != null) {
            PRECALC_CACHE.remove(up);
        }
    }
    
    /**
     * Validates the given MIME type and original file name against the allow-lists declared in {@code up}.
     * <p>If no allow-list is configured for a dimension (MIME or extension), that dimension is considered open.</p>
     *
     * @param originalName        user-provided original file name (nullable)
     * @param detectedContentType detected MIME type, e.g. {@code "image/png"} (nullable → treated as empty)
     * @param up                  upload policy (must not be null)
     * @throws IllegalArgumentException if the MIME type or extension is not allowed
     */
    public static void validate(String originalName, String detectedContentType, FileStorageProperties.Upload up) {
        Objects.requireNonNull(up, "upload config");
        
        Precalc pc = precalc(up);
        
        if (hasMimeRules(pc) && !isMimeAllowed(detectedContentType, pc)) {
            throw new IllegalArgumentException("Content-Type not allowed: " + detectedContentType);
        }
        
        if (hasExtensionRules(pc) && !isExtensionAllowed(originalName, pc)) {
            NameParts parts = splitName(originalName);
            String origExt = parts.extension();
            throw new IllegalArgumentException("File extension not allowed: " + origExt);
        }
    }
    
    /**
     * Split input into base name and extension (no path).
     */
    public static NameParts splitName(String input) {
        if (input == null) {
            return new NameParts("file", null);
        }
        
        String name = input.replace("\\", "/");
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            return new NameParts(name.substring(0, dot), name.substring(dot + 1));
        }
        
        return new NameParts(name, null);
    }
    
    /**
     * Build final file name following the configured strategy.
     */
    public static String buildFinalFileName(String original, FileStorageProperties.Upload up) {
        NameParts p = splitName(original);
        String base = sanitizeBaseName(p.baseName(), up);
        String ext = sanitizeExt(p.extension());
        
        final String pattern = "yyyyMMddHHmmssSSS";
        
        return switch (up.getNameStrategy()) {
            case ORIGINAL -> join(limit(base, up.getMaxNameLength()), ext);
            case UUID -> UUID.randomUUID().toString();
            case UUID_WITH_EXT -> join(UUID.randomUUID().toString(), ext);
            case NAME_TIMESTAMP -> {
                String ts = DateTimeFormatter.ofPattern(pattern).format(LocalDateTime.now(ZoneId.systemDefault()));
                yield join(limit(base, up.getMaxNameLength()) + up.getSeparator() + ts, ext);
            }
            case CUSTOM_PATTERN -> {
                String ts = DateTimeFormatter.ofPattern(pattern).format(LocalDateTime.now(ZoneId.systemDefault()));
                String name = limit(base, up.getMaxNameLength());
                String pat = (up.getCustomPattern() == null || up.getCustomPattern().isBlank())
                        ? "{name}_{uuidLast}_{timestamp}.{ext}" : up.getCustomPattern();
                
                UUID uuid = UUID.randomUUID();
                String uuidStr = uuid.toString();
                String uuidLast = uuidStr.substring(uuidStr.lastIndexOf('-') + 1);
                
                String result = pat.replace("{name}", name)
                        .replace("{ext}", ext == null ? "" : ext)
                        .replace("{uuid}", uuidStr)
                        .replace("{uuidLast}", uuidLast)
                        .replace("{timestamp}", ts);
                NameParts np = splitName(result);
                yield join(sanitizeBaseName(np.baseName(), up), sanitizeExt(np.extension()));
            }
        };
    }
    
    /**
     * Build group/date prefix: "group/.../" + "yyyy/MM/dd/" (if enabled).
     */
    public static String buildPrefix(String group, FileStorageProperties.Upload up) {
        StringBuilder sb = new StringBuilder();
        if (group != null && !group.isBlank()) {
            String g = trimAndCollapseSlashes(group);
            if (!g.isBlank()) {
                sb.append(g).append("/");
            }
        }
        if (up.isUseDatePath()) {
            String pattern = (up.getDatePathPattern() == null || up.getDatePathPattern().isBlank())
                    ? "yyyy/MM/dd" : up.getDatePathPattern();
            String path = DateTimeFormatter.ofPattern(pattern).format(LocalDateTime.now(ZoneId.systemDefault()));
            sb.append(path.endsWith("/") ? path : path + "/");
        }
        return sb.toString();
    }
    
    // region Internals
    
    /**
     * Strip leading/trailing '/' and collapse runs of '/' into one. Linear-time equivalent of
     * {@code replaceAll("^/+","").replaceAll("/+$","").replaceAll("/{2,}","/")}.
     */
    static String trimAndCollapseSlashes(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && s.charAt(start) == '/') {
            start++;
        }
        while (end > start && s.charAt(end - 1) == '/') {
            end--;
        }
        StringBuilder out = new StringBuilder(end - start);
        boolean prevSlash = false;
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c == '/') {
                if (!prevSlash) {
                    out.append(c);
                }
                prevSlash = true;
            } else {
                out.append(c);
                prevSlash = false;
            }
        }
        return out.toString();
    }

    
    /**
     * Whether MIME allow-list exists.
     */
    private static boolean hasMimeRules(Precalc pc) {
        return !pc.exactTypes.isEmpty() || !pc.typePrefixes.isEmpty();
    }
    
    /**
     * Whether extension allow-list exists.
     */
    private static boolean hasExtensionRules(Precalc pc) {
        return !pc.extensions.isEmpty();
    }
    
    /**
     * Check if detected MIME is allowed by either exact match or type-prefix (e.g., "image/*").
     *
     * @param detectedContentType detected MIME (nullable/blank means not allowed when rules exist)
     * @param pc                  precomputed rules
     * @return {@code true} if allowed
     */
    private static boolean isMimeAllowed(String detectedContentType, Precalc pc) {
        if (detectedContentType == null) {
            return false;
        }
        
        String ct = detectedContentType.toLowerCase(Locale.ROOT).trim();
        if (ct.isEmpty()) {
            return false;
        }
        
        if (pc.exactTypes.contains(ct)) {
            return true;
        }
        
        for (String prefix : pc.typePrefixes) {
            if (ct.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Check if file extension extracted from the original name is allowed.
     *
     * @param originalName original file name (nullable)
     * @param pc           precomputed rules
     * @return {@code true} if allowed
     */
    private static boolean isExtensionAllowed(String originalName, Precalc pc) {
        NameParts parts = splitName(originalName);
        String clean = sanitizeExt(parts.extension());
        return clean != null && pc.extensions.contains(clean);
    }
    
    private static String sanitizeBaseName(String base, FileStorageProperties.Upload up) {
        String s = (base == null || base.isBlank()) ? "file" : base;
        String rep = (up.getReplacementChar() == null || up.getReplacementChar().isEmpty()) ? "_" : up.getReplacementChar();
        
        if (up.isAscii()) {
            s = Normalizer.normalize(s, Normalizer.Form.NFD)
                    .replaceAll("\\p{InCombiningDiacriticalMarks}+", rep);
        }
        
        s = s.replaceAll("\\s+", rep).replaceAll("[^A-Za-z0-9._-]", rep);
        if (up.isLowerCase()) {
            s = s.toLowerCase(Locale.ROOT);
        }
        return s.isBlank() ? "file" : s;
    }
    
    private static String join(String base, String ext) {
        return (ext == null || ext.isBlank()) ? base : base + "." + ext;
    }
    
    private static String limit(String s, int max) {
        return (s != null && max > 0 && s.length() > max) ? s.substring(0, max) : s;
    }
    
    /**
     * Returns precomputed allow-lists for the given Upload config, building once per key.
     *
     * @param up upload policy (not null)
     * @return precomputed data
     */
    private static Precalc precalc(FileStorageProperties.Upload up) {
        return PRECALC_CACHE.computeIfAbsent(up, Precalc::from);
    }
    
    private static String sanitizeExt(String ext) {
        if (ext == null || ext.isBlank()) {
            return null;
        }
        String e = ext.replace(".", "").replaceAll("[^A-Za-z0-9]", "");
        return e.isBlank() ? null : e.toLowerCase(Locale.ROOT);
    }
    
    public record NameParts(String baseName, String extension) {
    }
    
    /**
     * Precomputed, normalized allow-lists for a single {@link FileStorageProperties.Upload} instance.
     * <ul>
     *   <li>{@code exactTypes}: full MIME strings like {@code "image/png"}.</li>
     *   <li>{@code typePrefixes}: prefixes like {@code "image/"} derived from {@code "image/*"}.</li>
     *   <li>{@code extensions}: sanitized, lower-case extensions like {@code "png"}.</li>
     * </ul>
     */
    private record Precalc(Set<String> exactTypes, Set<String> typePrefixes, Set<String> extensions) {
        
        /**
         * Builds a {@link Precalc} from the provided upload policy.
         * The resulting sets are unmodifiable and safe to share across threads.
         *
         * @param up upload policy (not null)
         * @return precomputed data
         */
        static Precalc from(FileStorageProperties.Upload up) {
            MimeBuckets mime = bucketizeMime(up.getAllowedContentTypes());
            Set<String> normExts = normalizeExtensions(up.getAllowedExtensions());
            
            return new Precalc(
                    Collections.unmodifiableSet(mime.exact()),
                    Collections.unmodifiableSet(mime.prefixes()),
                    Collections.unmodifiableSet(normExts)
            );
        }
        
        // region Helpers
        
        /**
         * Split raw MIME strings into exact matches and type prefixes (e.g. "image/*" -> "image/").
         */
        private static MimeBuckets bucketizeMime(Collection<String> allowedTypes) {
            if (allowedTypes == null || allowedTypes.isEmpty()) {
                return MimeBuckets.empty();
            }
            Set<String> exact = new HashSet<>();
            Set<String> prefixes = new HashSet<>();
            for (String raw : allowedTypes) {
                addType(raw, exact, prefixes);
            }
            return new MimeBuckets(exact, prefixes);
        }
        
        /**
         * Add a single raw MIME entry into the proper bucket.
         * Accepts null/blank safely.
         */
        private static void addType(String raw, Set<String> exact, Set<String> prefixes) {
            if (raw == null) {
                return;
            }
            String a = raw.toLowerCase(Locale.ROOT).trim();
            if (a.isEmpty()) {
                return;
            }
            if (a.endsWith("/*")) {
                // Keep "type/" as prefix (e.g., "image/*" -> "image/")
                String pref = a.substring(0, a.length() - 1);
                if (!pref.isBlank()) {
                    prefixes.add(pref);
                }
                return;
            }
            exact.add(a);
        }
        
        /**
         * Normalize extensions: strip dots/non-alnum, lower-case, drop blanks/nulls.
         */
        private static Set<String> normalizeExtensions(Collection<String> exts) {
            Set<String> norm = new HashSet<>();
            if (exts == null || exts.isEmpty()) {
                return norm;
            }
            for (String e : exts) {
                String s = sanitizeExt(e);
                if (s != null) {
                    norm.add(s);
                }
            }
            return norm;
        }
        
        /**
         * Tiny carrier for MIME buckets.
         */
        private record MimeBuckets(Set<String> exact, Set<String> prefixes) {
            private static MimeBuckets empty() {
                return new MimeBuckets(new HashSet<>(), new HashSet<>());
            }
        }
        
        // endregion
    }
    
    // endregion
}
