package com.business.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 30/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotifyAttachment implements Serializable {
    
    @Serial
    private static final long serialVersionUID = 4145158657367411991L;
    
    /**
     * File name shown to end users, e.g. {@code ticket.pdf}.
     */
    private String fileName;
    
    /**
     * Content type, e.g. {@code application/pdf}, {@code image/png}.
     */
    private String contentType;
    
    /**
     * File size in bytes (optional, for validation/limits).
     */
    private Long size;
    
    /**
     * Logical storage provider, e.g. {@code S3}, {@code MINIO}, {@code LOCAL}.
     */
    private String storage;
    
    /**
     * Object key/path inside the storage (preferred referencing mechanism).
     */
    private String objectKey;
    
    /**
     * Optional pre-signed or short-lived URL if direct download is intended.
     */
    private String url;
    
    /**
     * When {@code true}, suggest "inline" content disposition; otherwise "attachment".
     */
    private Boolean inline;
    
    /**
     * Content-ID for inline usage (e.g., {@code <logo@cid>}).
     */
    private String contentId;
    
    /**
     * Optional checksum (e.g., SHA-256 hex) for integrity checks.
     */
    private String checksum;
    
    /**
     * Free-form channel-specific metadata/headers (small key-value pairs only).
     */
    private Map<String, String> metadata;
}
