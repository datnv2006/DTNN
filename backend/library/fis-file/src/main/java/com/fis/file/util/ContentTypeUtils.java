package com.fis.file.util;

import com.fis.file.io.DetectedStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.config.TikaConfig;
import org.apache.tika.detect.Detector;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.mime.MediaType;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContentTypeUtils {
    
    private static final String OCTET = "application/octet-stream";
    private static final Tika TIKA = new Tika();
    private static final Detector DETECTOR = TikaConfig.getDefaultConfig().getDetector();
    
    /**
     * Peek size for non-destructive detection (64 KiB suits most formats).
     */
    private static final int DEFAULT_PEEK = 64 * 1024;
    
    /**
     * Detects the MIME type of in-memory data.
     *
     * @param data     file content as byte array (nullable/empty allowed)
     * @param fileName optional original file name to improve detection (nullable/blank allowed)
     * @return detected MIME type, or {@code application/octet-stream} if unknown
     */
    public static String detect(byte[] data, String fileName) {
        try {
            if (data != null && data.length > 0) {
                Metadata md = new Metadata();
                if (!isBlank(fileName)) {
                    md.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
                }
                try (TikaInputStream tis = TikaInputStream.get(data)) {
                    MediaType mt = DETECTOR.detect(tis, md);
                    String ct = toStringOrNull(mt);
                    if (!isBlankOrOctet(ct)) {
                        return ct;
                    }
                }
            }
            
            if (!isBlank(fileName)) {
                String byName = TIKA.detect(fileName);
                if (!isBlankOrOctet(byName)) {
                    return byName;
                }
            }
            
            if (data != null && data.length > 0) {
                String byBytes = TIKA.detect(data);
                if (!isBlankOrOctet(byBytes)) {
                    return byBytes;
                }
            }
        } catch (Exception ex) {
            log.debug("Content-type detection from bytes failed: {}", ex.toString());
        }
        
        return OCTET;
    }
    
    /**
     * Detects the MIME type of in-memory data without file name hint.
     *
     * @param data file content as byte array (nullable/empty allowed)
     * @return detected MIME type, or {@code application/octet-stream} if unknown
     */
    public static String detect(byte[] data) {
        return detect(data, null);
    }
    
    /**
     * Detects the MIME type from an {@link InputStream}.
     * <p><b>Note:</b> This method consumes and closes the provided stream. If you need
     * the stream afterward, buffer the content and use {@link #detect(byte[], String)} instead.
     *
     * @param in       input stream to analyze (must not be null)
     * @param fileName optional file name hint (nullable/blank allowed)
     * @return detected MIME type, or {@code application/octet-stream} if unknown
     * @throws IllegalArgumentException if {@code in} is null
     */
    public static String detect(InputStream in, String fileName) {
        Objects.requireNonNull(in, "inputStream");
        try (TikaInputStream tis = TikaInputStream.get(in)) {
            Metadata md = new Metadata();
            if (!isBlank(fileName)) {
                md.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
            }
            MediaType mt = DETECTOR.detect(tis, md);
            String ct = toStringOrNull(mt);
            if (!isBlankOrOctet(ct)) {
                return ct;
            }
        } catch (Exception ex) {
            log.debug("Content-type detection from inputstream failed: {}", ex.toString());
        }
        return OCTET;
    }
    
    /**
     * Detects the MIME type of a local file.
     *
     * @param filePath the file path to inspect (must not be null)
     * @return detected MIME type, or {@code application/octet-stream} if unknown
     * @throws IllegalArgumentException if {@code filePath} is null
     */
    public static String detect(Path filePath) {
        Objects.requireNonNull(filePath, "filePath");
        try {
            Metadata md = new Metadata();
            md.set(TikaCoreProperties.RESOURCE_NAME_KEY,
                    filePath.getFileName() != null ? filePath.getFileName().toString() : "");
            
            if (Files.isRegularFile(filePath)) {
                try (TikaInputStream tis = TikaInputStream.get(filePath)) {
                    MediaType mt = DETECTOR.detect(tis, md);
                    String ct = toStringOrNull(mt);
                    if (!isBlankOrOctet(ct)) {
                        return ct;
                    }
                }
            }
            
            // Fallbacks
            String byName = TIKA.detect(String.valueOf(filePath));
            if (!isBlankOrOctet(byName)) {
                return byName;
            }
            
            if (Files.isRegularFile(filePath)) {
                try (InputStream in = Files.newInputStream(filePath)) {
                    String byStream = TIKA.detect(in, String.valueOf(filePath));
                    if (!isBlankOrOctet(byStream)) {
                        return byStream;
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("Content-type detection from file path failed: {}", ex.toString());
        }
        
        return OCTET;
    }
    
    /**
     * Detects the MIME type of a local file (string overload).
     *
     * @param filePath file path as string (must not be null)
     * @return detected MIME type, or {@code application/octet-stream} if unknown
     * @throws IllegalArgumentException if {@code filePath} is null
     */
    public static String detect(String filePath) {
        return detect(Path.of(filePath));
    }
    
    /**
     * Detect MIME without losing data from the provided stream.
     * <p>Peeks up to {@value #DEFAULT_PEEK} bytes for detection, then returns a stream that yields
     * {@code peeked-bytes + remaining-original}.</p>
     *
     * @param in       original stream (must not be null)
     * @param fileName optional file name hint (nullable/blank allowed)
     * @return {@link DetectedStream} containing best-effort content type and a replayable stream
     * @throws IllegalArgumentException if {@code in} is null
     */
    public static DetectedStream detectPeek(InputStream in, String fileName) {
        return detectPeek(in, fileName, DEFAULT_PEEK);
    }
    
    /**
     * Same as {@link #detectPeek(InputStream, String)} but with a custom peek size.
     *
     * @param in         original stream (must not be null)
     * @param fileName   optional file name hint (nullable/blank allowed)
     * @param maxPeekBts number of bytes to peek (>= 1)
     * @return {@link DetectedStream} with content type and replayable stream
     * @throws IllegalArgumentException if {@code in} is null
     */
    public static DetectedStream detectPeek(InputStream in, String fileName, int maxPeekBts) {
        Objects.requireNonNull(in, "inputStream");
        if (maxPeekBts < 1) {
            maxPeekBts = 1;
        }
        try {
            byte[] head = readUpTo(in, maxPeekBts);
            
            // Detect from in-memory head (does not consume the rest of 'in')
            String ct = detect(head, fileName);
            if (isBlankOrOctet(ct)) {
                ct = OCTET;
            }
            
            // Return a stream starting from the beginning: head + remainder of 'in'
            InputStream reconstructed = new SequenceInputStream(new ByteArrayInputStream(head), in);
            return new DetectedStream(reconstructed, ct);
        } catch (IOException e) {
            // On error, keep the original stream and fall back to name-based detection
            String byName = !isBlank(fileName) ? TIKA.detect(fileName) : null;
            String ct = isBlankOrOctet(byName) ? OCTET : byName;
            return new DetectedStream(in, ct);
        }
    }
    
    // region Helpers
    
    private static boolean isBlank(String s) {
        return !StringUtils.hasText(s);
    }
    
    private static boolean isBlankOrOctet(String ct) {
        return isBlank(ct) || OCTET.equalsIgnoreCase(ct);
    }
    
    private static String toStringOrNull(MediaType mt) {
        return mt == null ? null : mt.toString();
    }
    
    /**
     * Read up to {@code limit} bytes from the stream; advances the stream by bytes read.
     */
    private static byte[] readUpTo(InputStream in, int limit) throws IOException {
        byte[] buf = new byte[Math.max(1, limit)];
        int off = 0;
        while (off < limit) {
            int n = in.read(buf, off, limit - off);
            if (n < 0) {
                break;
            }
            off += n;
        }
        if (off == buf.length) {
            return buf;
        }
        byte[] out = new byte[off];
        System.arraycopy(buf, 0, out, 0, off);
        return out;
    }
    
    // endregion
}
