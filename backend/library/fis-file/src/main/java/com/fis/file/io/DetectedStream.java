package com.fis.file.io;

import org.springframework.http.MediaType;

import java.io.InputStream;
import java.util.Objects;

/**
 * Result of a detection that preserves the data stream for later use.
 * The returned stream starts from the first byte of the original content.
 *
 * @author Phuc Vu Minh
 * @since 08/09/2025
 */
public record DetectedStream(InputStream stream, String contentType) {
    
    /**
     * @param contentType best-effort MIME type (never null; may be {@code application/octet-stream})
     * @param stream      replayable stream: {@code peeked-bytes + remaining-original}
     */
    public DetectedStream(InputStream stream, String contentType) {
        this.stream = Objects.requireNonNull(stream, "stream");
        this.contentType = contentType != null ? contentType : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }
}
