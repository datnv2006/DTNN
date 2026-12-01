package com.fis.file.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 09/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoredObject {
    
    /**
     * Unique identifier for the stored file (e.g., database ID or UUID).
     */
    private String id;
    
    /**
     * Storage provider name, e.g. {@code MINIO} or {@code S3}.
     */
    String provider;
    
    /**
     * Actual bucket used for storing the object.
     */
    String bucket;
    
    /**
     * Configured base path (logical folder).
     * <p>May be empty string if no base path is used.</p>
     */
    String basePath;
    
    /**
     * Relative object key (prefix + fileName) without base path.
     */
    String key;
    
    /**
     * Full object key, i.e. {@code basePath + key}.
     */
    String fullKey;
    
    /**
     * Original file name as uploaded by the user.
     */
    private String originalFilename;
    
    /**
     * MIME content type of the stored object.
     */
    String contentType;
    
    /**
     * Optional checksum (e.g., MD5 or SHA-256) of the stored object.
     * <p>Present only if checksum calculation is enabled in configuration.</p>
     */
    private String checksum;
    
    /**
     * Object size in bytes.
     */
    long size;
    
    /**
     * Optional presigned GET URL, returned only if configured.
     */
    String url;
    
    /**
     * Provider returned ETag.
     */
    private String etag;
    
    /**
     * Provider returned versionId (null if versioning is disabled).
     */
    private String versionId;
}
