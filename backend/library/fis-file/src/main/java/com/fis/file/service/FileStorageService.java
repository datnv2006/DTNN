package com.fis.file.service;

import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.ChecksumAlgorithm;
import com.fis.file.io.DetectedStream;
import com.fis.file.io.ReplayableUpload;
import com.fis.file.model.ObjectIdentifier;
import com.fis.file.model.StoredObject;
import com.fis.file.util.ChecksumUtils;
import com.fis.file.util.ContentTypeUtils;
import com.fis.file.util.FileUploadUtils;
import com.fis.file.util.StorageUtils;

import java.io.InputStream;
import java.net.URL;
import java.time.Duration;
import java.util.List;

/**
 * Abstraction of an object storage service (e.g., MinIO, Amazon S3).
 *
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
public interface FileStorageService {
    
    // ----------------------------------------------------------------------
    // Config
    // ----------------------------------------------------------------------
    
    /**
     * @return underlying storage configuration
     */
    FileStorageProperties.Storage getConfig();
    
    /**
     * @return configured default bucket name; may be {@code null} if not set
     */
    String getDefaultBucket();
    
    /**
     * @return configured base path (prefix) used to build object names; never {@code null}, may be blank
     */
    String getBasePath();
    
    // ----------------------------------------------------------------------
    // Buckets
    // ----------------------------------------------------------------------
    
    /**
     * List available buckets.
     *
     * @return bucket names; possibly empty if none or on provider error
     */
    List<String> listBuckets();
    
    /**
     * Check if a bucket exists.
     *
     * @param bucket bucket name (must be non-blank)
     * @return {@code true} if the bucket exists; otherwise {@code false}
     */
    boolean bucketExists(String bucket);
    
    /**
     * Create a bucket if it does not already exist.
     *
     * @param bucket bucket name (must be non-blank)
     * @throws RuntimeException on provider errors
     */
    void createBucket(String bucket);
    
    /**
     * Remove a bucket.
     *
     * @param bucket bucket name (must be non-blank)
     * @throws RuntimeException on provider errors
     */
    void removeBucket(String bucket);
    
    // ----------------------------------------------------------------------
    // Objects — existence & basic operations
    // ----------------------------------------------------------------------
    
    /**
     * Check whether an object exists.
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param key       object key
     * @param versionId optional version identifier; if {@code null}, checks the latest version
     * @return {@code true} if present; otherwise {@code false}
     */
    boolean exists(String bucket, String key, String versionId);
    
    /**
     * Check whether an object exists.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @return {@code true} if present; otherwise {@code false}
     */
    default boolean exists(String bucket, String key) {
        return exists(bucket, key, null);
    }
    
    /**
     * Upload a local file to storage.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param basePath    optional base path override; if null/blank, the configured basePath is used
     * @param key         object key (relative to {@code basePath})
     * @param filePath    absolute or relative local file path
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    StoredObject uploadFile(String bucket, String basePath, String key, String filePath, String contentType);
    
    /**
     * Upload a local file to storage.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param filePath    absolute or relative local file path
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    default StoredObject uploadFile(String bucket, String key, String filePath, String contentType) {
        return uploadFile(bucket, null, key, filePath, contentType);
    }
    
    /**
     * Convenience overload that does not specify {@code contentType}.
     *
     * @param bucket   bucket name; if null/blank, uses default
     * @param key      object key (relative to {@code basePath})
     * @param filePath absolute or relative local file path
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     * @see #uploadFile(String, String, String, String)
     */
    default StoredObject uploadFile(String bucket, String key, String filePath) {
        return uploadFile(bucket, key, filePath, null);
    }
    
    /**
     * Upload an in-memory byte array.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param basePath    optional base path override; if null/blank, the configured basePath is used
     * @param key         object key (relative to {@code basePath})
     * @param data        content bytes (non-null)
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    StoredObject put(String bucket, String basePath, String key, byte[] data, String contentType);
    
    /**
     * Upload an in-memory byte array.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param data        content bytes (non-null)
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    default StoredObject put(String bucket, String key, byte[] data, String contentType) {
        return put(bucket, null, key, data, contentType);
    }
    
    /**
     * Convenience overload that does not specify {@code contentType}.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key (relative to {@code basePath})
     * @param data   content bytes (non-null)
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     * @see #put(String, String, byte[], String)
     */
    default StoredObject put(String bucket, String key, byte[] data) {
        return put(bucket, key, data, null);
    }
    
    /**
     * Upload from a streaming source.
     *
     * <p>If {@code size} is negative, it denotes unknown length; implementations should use multipart
     * upload with a sensible default part size.</p>
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param basePath    optional base path override; if null/blank, the configured basePath is used
     * @param key         object key (relative to {@code basePath})
     * @param inputStream input stream (implementations may close it)
     * @param size        exact length in bytes, or negative if unknown
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    StoredObject putStream(String bucket, String basePath, String key, InputStream inputStream, long size, String contentType);
    
    /**
     * Upload from a streaming source.
     *
     * <p>If {@code size} is negative, it denotes unknown length; implementations should use multipart
     * upload with a sensible default part size.</p>
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param inputStream input stream (implementations may close it)
     * @param size        exact length in bytes, or negative if unknown
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     */
    default StoredObject putStream(String bucket, String key, InputStream inputStream, long size, String contentType) {
        return putStream(bucket, null, key, inputStream, size, contentType);
    }
    
    /**
     * Convenience overload: known size, no {@code contentType}.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param inputStream input stream (implementations may close it)
     * @param size        exact length in bytes, or negative if unknown
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     * @see #putStream(String, String, InputStream, long, String)
     */
    default StoredObject putStream(String bucket, String key, InputStream inputStream, long size) {
        return putStream(bucket, key, inputStream, size, null);
    }
    
    /**
     * Convenience overload: unknown size, with {@code contentType}.
     *
     * <p>This variant is useful when the stream length is not known in advance.
     * The implementation should fall back to multipart upload or equivalent provider logic.</p>
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param inputStream input stream (implementations may close it)
     * @param contentType optional MIME type; if null, implementation may infer or default
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     * @see #putStream(String, String, InputStream, long, String)
     */
    default StoredObject putStream(String bucket, String key, InputStream inputStream, String contentType) {
        return putStream(bucket, key, inputStream, -1L, contentType);
    }
    
    /**
     * Convenience overload: unknown size, no {@code contentType}.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key (relative to {@code basePath})
     * @param inputStream input stream (implementations may close it)
     * @return metadata of the stored object
     * @throws RuntimeException on provider errors
     * @see #putStream(String, String, InputStream, long, String)
     */
    default StoredObject putStream(String bucket, String key, InputStream inputStream) {
        return putStream(bucket, key, inputStream, -1L, null);
    }
    
    /**
     * Download entire object into memory.
     *
     * <p>Implementations may return {@code null} when the object does not exist.</p>
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param key       object key
     * @param versionId optional version identifier; if {@code null}, fetches the latest version
     * @return bytes, or {@code null} if absent
     * @throws RuntimeException on provider errors
     */
    byte[] get(String bucket, String key, String versionId);
    
    /**
     * Download entire object into memory.
     *
     * <p>Implementations may return {@code null} when the object does not exist.</p>
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @return bytes, or {@code null} if absent
     * @throws RuntimeException on provider errors
     */
    default byte[] get(String bucket, String key) {
        return get(bucket, key, null);
    }
    
    /**
     * Open a streaming download for an object.
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param key       object key
     * @param versionId optional version identifier; if {@code null}, fetches the latest version
     * @return input stream (caller should close)
     * @throws RuntimeException on provider errors
     */
    InputStream getStream(String bucket, String key, String versionId);
    
    /**
     * Open a streaming download for an object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @return input stream (caller should close)
     * @throws RuntimeException on provider errors
     */
    default InputStream getStream(String bucket, String key) {
        return getStream(bucket, key, null);
    }
    
    /**
     * Delete a single object.
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param key       object key
     * @param versionId optional version identifier; if {@code null}, deletes the latest version
     * @throws RuntimeException on provider errors
     */
    void delete(String bucket, String key, String versionId);
    
    /**
     * Delete a single object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @throws RuntimeException on provider errors
     */
    default void delete(String bucket, String key) {
        delete(bucket, key, null);
    }
    
    /**
     * Delete multiple objects in batch. No-op if {@code objects} is null/empty.
     *
     * <p>If an entry's {@code versionId} is {@code null}, the latest version (or a delete marker if
     * versioning is enabled) will be removed. Otherwise, the specific version is deleted.</p>
     *
     * @param bucket  bucket name; if null/blank, uses default
     * @param objects list of object identifiers (key + optional versionId)
     * @throws RuntimeException on provider errors
     */
    void deleteAll(String bucket, List<ObjectIdentifier> objects);
    
    /**
     * Delete multiple objects in batch by their keys.
     * No-op if {@code keys} is null/empty.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param keys   list of object keys (non-null entries expected)
     * @throws RuntimeException on provider errors
     */
    default void deleteAllByKeys(String bucket, List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<ObjectIdentifier> objects = keys.stream()
                .map(key -> ObjectIdentifier.builder().key(key).build())
                .toList();
        deleteAll(bucket, objects);
    }
    
    /**
     * List objects key under a directory.
     *
     * @param bucket             bucket name; if null/blank, uses default
     * @param prefix             object key prefix; null/blank means root
     * @param recursive          if {@code true}, list recursively
     * @param excludeDirectories if {@code true}, skip directory placeholders
     * @return keys relative to {@code basePath}
     */
    List<String> list(String bucket, String prefix, boolean recursive, boolean excludeDirectories);
    
    /**
     * List object identifiers under a directory.
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param prefix    object key prefix; null/blank means root
     * @param recursive if {@code true}, list recursively
     * @return object identifiers (key + versionId) relative to {@code basePath}
     */
    List<ObjectIdentifier> listObjects(String bucket, String prefix, boolean recursive, boolean excludeDirectories);
    
    /**
     * Copy an object to a new location (possibly across buckets).
     *
     * @param sourceBucket    optional source bucket; if null/blank, the default bucket is used
     * @param sourceKey       source key
     * @param sourceVersionId optional version ID of the source object; if null/blank, the latest version is used
     * @param targetBucket    optional target bucket; if null/blank, the default bucket is used
     * @param targetKey       target key
     * @throws RuntimeException on provider errors
     */
    void copy(String sourceBucket, String sourceKey, String sourceVersionId, String targetBucket, String targetKey);
    
    /**
     * Copy an object to a new location (possibly across buckets).
     *
     * @param sourceBucket optional source bucket; if null/blank, the default bucket is used
     * @param sourceKey    source key
     * @param targetBucket optional target bucket; if null/blank, the default bucket is used
     * @param targetKey    target key
     * @throws RuntimeException on provider errors
     */
    default void copy(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        copy(sourceBucket, sourceKey, null, targetBucket, targetKey);
    }
    
    // ----------------------------------------------------------------------
    // Pre-signed URLs
    // ----------------------------------------------------------------------
    
    /**
     * Generate a pre-signed GET URL for reading an object.
     *
     * @param bucket    bucket name; if null/blank, uses default
     * @param key       object key
     * @param versionId optional version ID of the object; if null/blank, the latest version is used
     * @param expiry    desired validity duration; if null, implementation should use configured default
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    URL presignGet(String bucket, String key, String versionId, Duration expiry);
    
    /**
     * Generate a pre-signed GET URL for reading an object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @param expiry desired validity duration; if null, implementation should use configured default
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    default URL presignGet(String bucket, String key, Duration expiry) {
        return presignGet(bucket, key, null, expiry);
    }
    
    /**
     * Generate a pre-signed GET URL for reading an object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    default URL presignGet(String bucket, String key) {
        return presignGet(bucket, key, null);
    }
    
    /**
     * Generate a pre-signed PUT URL for uploading an object.
     *
     * @param bucket      bucket name; if null/blank, uses default
     * @param key         object key
     * @param expiry      desired validity duration; if null, implementation should use configured default
     * @param contentType optional MIME type to bind to the upload; may be null
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    URL presignPut(String bucket, String key, Duration expiry, String contentType);
    
    /**
     * Generate a pre-signed PUT URL for uploading an object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @param expiry desired validity duration; if null, implementation should use configured default
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    default URL presignPut(String bucket, String key, Duration expiry) {
        return presignPut(bucket, key, expiry, null);
    }
    
    /**
     * Generate a pre-signed PUT URL for uploading an object.
     *
     * @param bucket bucket name; if null/blank, uses default
     * @param key    object key
     * @return a HTTP URL usable by clients within the validity window
     * @throws RuntimeException on provider errors
     */
    default URL presignPut(String bucket, String key) {
        return presignPut(bucket, key, null, null);
    }
    
    // ----------------------------------------------------------------------
    // Policy-aware helpers
    // ----------------------------------------------------------------------
    
    /**
     * Uploads a file from a byte array into object storage, applying the module's upload policy.
     *
     * <p>The method normalizes the final file name, builds a prefix from {@code group} and
     * date-based folders, and validates/detects content type from the file data and name.</p>
     *
     * @param bucket           bucket name; if null/blank, uses default
     * @param basePath         base path override; if null/blank, uses configured basePath
     * @param group            optional prefix grouping
     * @param data             file content (non-null)
     * @param originalFilename original file name (used for extension and MIME detection)
     * @return metadata of the stored object (bucket, key, size, contentType, URL, etc.)
     * @throws RuntimeException if validation or provider operation fails
     */
    StoredObject putAuto(String bucket, String basePath, String group, byte[] data, String originalFilename);
    
    /**
     * Uploads a file from a byte array with default basePath.
     *
     * <p>Shortcut for {@code basePath = null}.</p>
     *
     * @param bucket           bucket name; if null/blank, uses default
     * @param group            optional prefix grouping
     * @param data             file content (non-null)
     * @param originalFilename original file name (used for extension and MIME detection)
     * @return metadata of the stored object (bucket, key, size, contentType, URL, etc.)
     * @throws RuntimeException if validation or provider operation fails
     */
    default StoredObject putAuto(String bucket, String group, byte[] data, String originalFilename) {
        return putAuto(bucket, null, group, data, originalFilename);
    }
    
    /**
     * Uploads file content from an {@link InputStream} into object storage.
     *
     * <p>Closes the stream after upload. If {@code size} is negative,
     * the length is treated as unknown. The {@code originalFilename}
     * is used for extension and MIME detection.</p>
     *
     * @param bucket           bucket name; if null/blank, uses default
     * @param basePath         base path override; if null/blank, uses configured basePath
     * @param group            optional prefix grouping
     * @param inputStream      file data stream (closed after use)
     * @param size             number of bytes, or negative if unknown
     * @param originalFilename original file name
     * @return metadata of the stored object
     * @throws RuntimeException if validation or provider operation fails
     */
    StoredObject putAutoStream(String bucket, String basePath, String group, InputStream inputStream, long size, String originalFilename);

    URL presignPut(String bucket, String key, String group, Duration expiry, String contentType);
    
    /**
     * Uploads from stream with unknown size.
     *
     * <p>Shortcut for {@code size = -1}.</p>
     *
     * @param bucket           bucket name; if null/blank, uses default
     * @param basePath         base path override; if null/blank, uses configured basePath
     * @param group            optional prefix grouping
     * @param inputStream      file data stream (closed after use)
     * @param originalFilename original file name
     * @return metadata of the stored object
     * @throws RuntimeException if validation or provider operation fails
     */
    default StoredObject putAutoStream(String bucket, String basePath, String group, InputStream inputStream, String originalFilename) {
        return putAutoStream(bucket, basePath, group, inputStream, -1L, originalFilename);
    }
    
    /**
     * Uploads from stream with unknown size and default basePath.
     *
     * <p>Shortcut for {@code basePath = null, size = -1}.</p>
     *
     * @param bucket           bucket name; if null/blank, uses default
     * @param group            optional prefix grouping
     * @param inputStream      file data stream (closed after use)
     * @param originalFilename original file name
     * @return metadata of the stored object
     * @throws RuntimeException if validation or provider operation fails
     */
    default StoredObject putAutoStream(String bucket, String group, InputStream inputStream, String originalFilename) {
        return putAutoStream(bucket, null, group, inputStream, -1L, originalFilename);
    }
    
    // ----------------------------------------------------------------------
    // Internals
    // ----------------------------------------------------------------------
    
    default String fullKey(String basePath, String relative) {
        return StorageUtils.baseJoin(resolveBasePath(basePath), relative);
    }
    
    default String resolveBasePath(String basePath) {
        return (basePath == null || basePath.isBlank()) ? getConfig().getBasePath() : basePath;
    }
    
    default String resolveBucket(String bucket) {
        return StorageUtils.resolveBucket(bucket, getConfig().getBucket());
    }
    
    default Duration resolveExpiry(Duration request) {
        return request != null ? request : getConfig().getPresignExpiry();
    }
    
    default Duration nonNull(Duration d) {
        return d != null ? d : Duration.ZERO;
    }
    
    /**
     * Common upload flow for byte[]: detect, validate, build key, upload,
     * optionally presign and compute checksum, then return StoredObject.
     *
     * @param provider       storage provider (e.g. S3, MINIO)
     * @param resolvedBucket resolved bucket name (not null)
     * @param basePath       base path (may be blank)
     * @param group          logical group for prefix building (nullable)
     * @param data           file content (nullable; treated as size=0)
     * @param originalName   original filename (used for validation/final name)
     * @return fully built StoredObject
     */
    default StoredObject doUploadBytes(final String provider,
                                       final String resolvedBucket,
                                       final String basePath,
                                       final String group,
                                       final byte[] data,
                                       final String originalName) {
        // Detect content-type first
        final String contentType = ContentTypeUtils.detect(data, originalName);
        
        // Validate + build names/keys
        final PreparedUpload pu = prepareUpload(originalName, contentType, group, basePath);
        
        // Upload bytes
        StoredObject putResult = put(resolvedBucket, basePath, pu.key(), data, contentType);
        
        // Optional presigned URL
        String url = buildPresignedUrl(resolvedBucket, pu.fullKey, putResult.getVersionId());
        
        // Optional checksum
        String checksum = null;
        final ChecksumAlgorithm alg = getConfig().getUpload().getChecksumAlgorithm();
        if (alg != ChecksumAlgorithm.NONE) {
            checksum = ChecksumUtils.calculateChecksum(data, alg);
        }
        
        // Build StoredObject
        return StoredObject.builder()
                .provider(provider)
                .bucket(resolvedBucket)
                .basePath(resolveBasePath(basePath))
                .key(pu.key())
                .fullKey(pu.fullKey())
                .contentType(contentType)
                .checksum(checksum)
                .size(data == null ? 0L : data.length)
                .url(url)
                .etag(putResult.getEtag())
                .versionId(putResult.getVersionId())
                .build();
    }
    
    /**
     * Common upload flow for InputStream:
     * detect → validate → build key → buffer repeatable payload → checksum → upload → optional presign.
     *
     * <p>Notes:
     * <ul>
     *   <li>Small payloads use memory; larger payloads use a temporary file, removed on close.</li>
     *   <li>Checksum is calculated once; SDK reads/resets cannot affect the result.</li>
     *   <li>The provided inputStream must not be reused after calling this method.</li>
     *   <li>Unknown length is resolved before calling the storage provider.</li>
     * </ul>
     *
     * @param provider       storage provider (e.g., "S3", "MINIO")
     * @param resolvedBucket resolved bucket name (not null)
     * @param basePath       base path (may be blank)
     * @param group          logical group for prefix building (nullable)
     * @param inputStream    content stream (not reused after call)
     * @param sizeHint       known size or negative if unknown
     * @param originalName   original filename for detection/validation
     * @return fully built StoredObject ready for returning to caller
     */
    default StoredObject doUploadStream(final String provider,
                                        final String resolvedBucket,
                                        final String basePath,
                                        final String group,
                                        final InputStream inputStream,
                                        final long sizeHint,
                                        final String originalName) {
        // Detect with bounded peek
        final DetectedStream ds = ContentTypeUtils.detectPeek(inputStream, originalName);
        final String contentType = ds.contentType();
        
        // Validate + build names/keys
        final PreparedUpload pu = prepareUpload(originalName, contentType, group, basePath);
        
        // Checksum policy
        final ChecksumAlgorithm alg = getConfig().getUpload().getChecksumAlgorithm();
        final boolean withChecksum = (alg != ChecksumAlgorithm.NONE);
        
        final StoredObject putResult;
        final long uploadedBytes;
        final String checksum;
        
        // Build wrapper chain & ensure everything is closed in all cases
        try (ReplayableUpload payload = ReplayableUpload.buffer(ds.stream());
             InputStream upload = payload.openStream()) {
            if (sizeHint >= 0 && sizeHint != payload.size()) {
                throw new java.io.IOException("Upload length does not match the supplied size");
            }
            // Tính một lần trên nội dung, không băm lại mỗi lần SDK reset/retry.
            checksum = withChecksum ? ChecksumUtils.calculateChecksum(upload, alg) : null;
            upload.reset();
            putResult = putStream(resolvedBucket, basePath, pu.key(), upload, payload.size(), contentType);
            uploadedBytes = payload.size();
        } catch (Exception ex) {
            throw new RuntimeException("Stream upload failed for key=" + pu.fullKey(), ex);
        }
        
        // Compute checksum if enabled
        
        // Optional presigned GET URL
        final String url = buildPresignedUrl(resolvedBucket, pu.fullKey, putResult.getVersionId());
        
        // Build and return StoredObject
        return StoredObject.builder()
                .provider(provider)
                .bucket(resolvedBucket)
                .basePath(resolveBasePath(basePath))
                .key(pu.key)
                .fullKey(pu.fullKey)
                .contentType(contentType)
                .checksum(checksum)
                .size(uploadedBytes)
                .url(url)
                .etag(putResult.getEtag())
                .versionId(putResult.getVersionId())
                .build();
    }
    
    /**
     * Validate against upload policy and build final names/keys.
     *
     * <p>Steps:
     * <ol>
     *   <li>Validate {@code originalName} and {@code contentType} against current upload policy;</li>
     *   <li>Build final file name, prefix, object key, and fullKey (basePath + key).</li>
     * </ol>
     *
     * @param originalName original filename (not null)
     * @param contentType  resolved MIME type (not null)
     * @param group        logical group for prefix building (nullable)
     * @param basePath     base path/prefix (may be blank)
     * @return immutable container of derived names/keys
     */
    default PreparedUpload prepareUpload(final String originalName,
                                         final String contentType,
                                         final String group,
                                         final String basePath) {
        // Validate against current upload policy
        FileUploadUtils.validate(originalName, contentType, getConfig().getUpload());
        
        // Build final file name / prefix / key / fullKey
        final String fileName = FileUploadUtils.buildFinalFileName(originalName, getConfig().getUpload());
        final String prefix = FileUploadUtils.buildPrefix(group, getConfig().getUpload());
        final String key = prefix + fileName;
        final String finalKey = fullKey(basePath, key);
        
        return new PreparedUpload(fileName, key, finalKey);
    }
    
    private String buildPresignedUrl(String bucket, String fullKey, String versionId) {
        if (!getConfig().getUpload().isReturnPresignedOnUpload()) {
            return null;
        }
        
        Duration exp = getConfig().getUpload().getReturnPresignedExpiry();
        if (exp == null) {
            exp = getConfig().getPresignExpiry();
        }
        
        return presignGet(bucket, fullKey, versionId, exp).toString();
    }
    
    
    record PreparedUpload(String fileName, String key, String fullKey) {
    }
}
