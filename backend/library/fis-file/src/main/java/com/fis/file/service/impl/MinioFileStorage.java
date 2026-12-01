package com.fis.file.service.impl;

import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.FileStorageProvider;
import com.fis.file.model.ObjectIdentifier;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageService;
import com.fis.file.util.StorageUtils;
import io.minio.*;
import io.minio.errors.ErrorResponseException;
import io.minio.errors.InsufficientDataException;
import io.minio.errors.InternalException;
import io.minio.errors.InvalidResponseException;
import io.minio.errors.ServerException;
import io.minio.errors.XmlParserException;
import io.minio.http.Method;
import io.minio.messages.*;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
@Slf4j
public class MinioFileStorage implements FileStorageService {
    
    private static final long DEFAULT_PART_SIZE = 10L * 1024 * 1024; // 10MB
    
    private final MinioClient client;
    private final FileStorageProperties.Storage cfg;
    
    public MinioFileStorage(FileStorageProperties.Storage cfg) {
        this.cfg = Objects.requireNonNull(cfg, "cfg");
        this.client = buildClient(cfg);
        if (cfg.isCreateBucket() && StringUtils.hasText(cfg.getBucket())) {
            ensureBucket(cfg.getBucket());
        }
    }
    
    // region Config
    
    @Override
    public FileStorageProperties.Storage getConfig() {
        return this.cfg;
    }
    
    @Override
    public String getDefaultBucket() {
        return this.cfg.getBucket();
    }
    
    @Override
    public String getBasePath() {
        return this.cfg.getBasePath();
    }
    
    // endregion
    
    // region Buckets
    
    @Override
    public List<String> listBuckets() {
        try {
            return client.listBuckets().stream().map(Bucket::name).toList();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
    
    @Override
    public boolean bucketExists(String bucket) {
        try {
            return client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        } catch (Exception e) {
            return false;
        }
    }
    
    @Override
    public void createBucket(String bucket) {
        try {
            if (!bucketExists(bucket)) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("Created new bucket: {}", bucket);
            } else {
                log.debug("Bucket already exists: {}", bucket);
            }
        } catch (Exception e) {
            throw new RuntimeException("MinIO createBucket failed: " + bucket, e);
        }
    }
    
    @Override
    public void removeBucket(String bucket) {
        try {
            client.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
            log.info("Successfully removed bucket: {}", bucket);
        } catch (Exception e) {
            throw new RuntimeException("MinIO removeBucket failed: " + bucket, e);
        }
    }
    
    // endregion
    
    // region Objects
    
    @Override
    public boolean exists(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Checking existence of object in MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            StatObjectArgs.Builder builder = StatObjectArgs.builder().bucket(b).object(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            client.statObject(builder.build());
            log.info("Object exists in MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
            return true;
        } catch (Exception e) {
            log.warn("Object does not exist or cannot be accessed in MinIO: bucket={}, key={}", b, object);
            return false;
        }
    }
    
    @Override
    public StoredObject uploadFile(String bucket, String basePath, String key, String filePath, String contentType) {
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        
        log.debug("Uploading file to MinIO: bucket={}, object={}, file={}, contentType={}",
                b, object, filePath, contentType);
        
        try {
            UploadObjectArgs.Builder builder = UploadObjectArgs.builder()
                    .bucket(b)
                    .object(object)
                    .filename(filePath);
            if (contentType != null) {
                builder.contentType(contentType);
            }
            
            ObjectWriteResponse response = client.uploadObject(builder.build());
            log.info("Successfully uploaded file: bucket={}, object={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(-1)
                    .etag(response.etag())
                    .versionId(response.versionId())
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("MinIO uploadObject failed: " + object, e);
        }
    }
    
    @Override
    public StoredObject put(String bucket, String basePath, String key, byte[] data, String contentType) {
        Objects.requireNonNull(data, "Argument 'data' must not be null");
        
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        
        int size = data.length;
        log.debug("Putting object to MinIO: bucket={}, key={}, size={}, contentType={}",
                b, object, size, contentType);
        
        try (ByteArrayInputStream in = new ByteArrayInputStream(data)) {
            PutObjectArgs.Builder builder = PutObjectArgs.builder()
                    .bucket(b)
                    .object(object)
                    .stream(in, size, -1);
            if (contentType != null) {
                builder.contentType(contentType);
            }
            
            ObjectWriteResponse response = client.putObject(builder.build());
            log.info("Successfully put object to MinIO: bucket={}, key={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(size)
                    .etag(response.etag())
                    .versionId(response.versionId())
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("MinIO put failed for key=" + object, e);
        }
    }
    
    @Override
    public StoredObject putStream(String bucket, String basePath, String key, InputStream inputStream, long size, String contentType) {
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        
        long objectSize = size >= 0 ? size : -1L; // Unknown length = -1
        log.debug("Uploading stream to MinIO: bucket={}, key={}, size={}, contentType={}",
                b, object, (objectSize >= 0 ? objectSize : "unknown"),
                (contentType != null ? contentType : "default"));
        
        try {
            PutObjectArgs.Builder builder = PutObjectArgs.builder()
                    .bucket(b)
                    .object(object)
                    .stream(inputStream, objectSize, DEFAULT_PART_SIZE);
            if (contentType != null) {
                builder.contentType(contentType);
            }
            
            ObjectWriteResponse response = client.putObject(builder.build());
            log.info("Successfully uploaded stream to MinIO: bucket={}, key={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(objectSize)
                    .etag(response.etag())
                    .versionId(response.versionId())
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("MinIO putStream failed for key=" + object, e);
        }
    }
    
    @Override
    @SuppressWarnings("java:S1168") // null = object không tồn tại — hợp đồng FileStorageService#get (như CephFileStorage)
    public byte[] get(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        
        log.debug("Downloading object from MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
        
        GetObjectArgs.Builder builder = GetObjectArgs.builder().bucket(b).object(object);
        if (StringUtils.hasText(versionId)) {
            builder.versionId(versionId);
        }
        
        try (GetObjectResponse resp = client.getObject(builder.build())) {
            byte[] data = resp.readAllBytes();
            log.info("Successfully downloaded object from MinIO: bucket={}, key={}, versionId={}, size={} bytes",
                    b, object, versionId, data.length);
            
            return data;
        } catch (ErrorResponseException e) {
            if (e.errorResponse() != null && "NoSuchKey".equals(e.errorResponse().code())) {
                log.warn("Object not found in MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
                return null;
            }
            throw new RuntimeException("MinIO get failed for key=" + object, e);
        } catch (Exception e) {
            throw new RuntimeException("MinIO get failed for key=" + object, e);
        }
    }
    
    @Override
    public InputStream getStream(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Opening stream from MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            GetObjectArgs.Builder builder = GetObjectArgs.builder().bucket(b).object(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            InputStream stream = client.getObject(builder.build());
            log.info("Successfully opened stream from MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
            return stream;
        } catch (Exception e) {
            throw new RuntimeException("MinIO getStream failed for key=" + object, e);
        }
    }
    
    @Override
    public void delete(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Deleting object from MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            RemoveObjectArgs.Builder builder = RemoveObjectArgs.builder().bucket(b).object(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            client.removeObject(builder.build());
            log.info("Successfully deleted object from MinIO: bucket={}, key={}, versionId={}", b, object, versionId);
        } catch (Exception e) {
            throw new RuntimeException("MinIO delete failed for key=" + object, e);
        }
    }
    
    @Override
    public void deleteAll(String bucket, List<ObjectIdentifier> objects) {
        if (objects == null || objects.isEmpty()) {
            log.debug("deleteAll called with empty object list, nothing to delete.");
            return;
        }
        
        String b = resolveBucket(bucket);
        log.debug("Deleting multiple objects from MinIO: bucket={}, count={}", b, objects.size());
        try {
            List<DeleteObject> list = objects.stream().map(obj -> {
                String key = StorageUtils.normalizeKey(obj.getKey());
                String versionId = obj.getVersionId();
                return StringUtils.hasText(versionId) ? new DeleteObject(key, versionId) : new DeleteObject(key);
            }).toList();
            
            Iterable<Result<DeleteError>> errors = client.removeObjects(RemoveObjectsArgs.builder()
                    .bucket(b)
                    .objects(list)
                    .build());
            
            for (Result<DeleteError> r : errors) {
                // Force iteration to surface errors (if any)
                r.get();
            }
            log.info("Successfully deleted {} objects from MinIO: bucket={}", objects.size(), b);
        } catch (Exception e) {
            log.error("Failed to delete objects from MinIO: bucket={}, keysCount={}", b, objects.size(), e);
        }
    }
    
    @Override
    public List<String> list(String bucket, String prefix, boolean recursive, boolean excludeDirectories) {
        String b = resolveBucket(bucket);
        String dir = StorageUtils.normalizeKey(prefix);
        
        log.debug("Listing objects key from MinIO: bucket={}, prefix={}, recursive={}, excludeDirectories={}",
                b, dir, recursive, excludeDirectories);
        
        List<String> out = new ArrayList<>();
        try {
            List<Item> items = getItems(b, dir, recursive, excludeDirectories);
            for (Item item : items) {
                out.add(item.objectName());
            }
            
            log.info("Listed {} objects key under bucket={} prefix={}", out.size(), b, dir);
        } catch (Exception e) {
            log.error("Failed to list objects key: bucket={}, prefix={}", b, dir, e);
        }
        return out;
    }
    
    @Override
    public List<ObjectIdentifier> listObjects(String bucket, String prefix, boolean recursive, boolean excludeDirectories) {
        String b = resolveBucket(bucket);
        String pfx = StorageUtils.normalizeKey(prefix);
        
        log.debug("Listing objects from MinIO: bucket={}, prefix={}, recursive={}, excludeDirectories={}",
                b, pfx, recursive, excludeDirectories);
        
        List<ObjectIdentifier> out = new ArrayList<>();
        try {
            List<Item> items = getItems(b, pfx, recursive, excludeDirectories);
            for (Item item : items) {
                ObjectIdentifier obj = ObjectIdentifier.builder()
                        .key(item.objectName())
                        .versionId(item.versionId())
                        .build();
                out.add(obj);
            }
            
            log.info("Listed {} objects under bucket={} prefix={}", out.size(), b, pfx);
        } catch (Exception e) {
            log.error("Failed to list objects: bucket={}, prefix={}", b, pfx, e);
        }
        return out;
    }
    
    @Override
    public void copy(String sourceBucket, String sourceKey, String sourceVersionId, String targetBucket, String targetKey) {
        String srcB = resolveBucket(sourceBucket);
        String dstB = resolveBucket(targetBucket);
        String srcObject = StorageUtils.normalizeKey(sourceKey);
        String dstObject = StorageUtils.normalizeKey(targetKey);
        
        log.debug("Copying object from MinIO: sourceBucket={}, sourceKey={}, sourceVersionId={}, targetBucket={}, targetKey={}",
                srcB, srcObject, sourceVersionId, dstB, dstObject);
        
        try {
            CopySource.Builder srcBuilder = CopySource.builder().bucket(srcB).object(srcObject);
            if (StringUtils.hasText(sourceVersionId)) {
                srcBuilder.versionId(sourceVersionId);
            }
            
            client.copyObject(CopyObjectArgs.builder()
                    .source(srcBuilder.build())
                    .bucket(dstB)
                    .object(dstObject)
                    .build());
            log.info("Successfully copied object in MinIO: {}:{} -> {}:{}", srcB, srcObject, dstB, dstObject);
        } catch (Exception e) {
            throw new RuntimeException("MinIO copy failed: " + e.getMessage(), e);
        }
    }
    
    // endregion
    
    // region Pre-signed URLs
    
    @Override
    public URL presignGet(String bucket, String key, String versionId, Duration expiry) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        Duration exp = resolveExpiry(expiry);
        
        log.debug("Generating presigned GET URL for MinIO object: bucket={}, key={}, versionId={}, expiry={}",
                b, object, versionId, exp);
        
        try {
            GetPresignedObjectUrlArgs.Builder builder = GetPresignedObjectUrlArgs.builder()
                    .bucket(b)
                    .object(object)
                    .method(Method.GET)
                    .expiry((int) exp.getSeconds());
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            String url = client.getPresignedObjectUrl(builder.build());
            URL result = new URL(url);
            log.info("Successfully generated presigned GET URL for MinIO: bucket={}, key={}, versionId={}, expiry={}s",
                    b, object, versionId, exp.getSeconds());
            
            return result;
        } catch (Exception e) {
            throw new RuntimeException("MinIO presign GET failed for key=" + object, e);
        }
    }
    
    @Override
    public URL presignPut(String bucket, String key, Duration expiry, String contentType) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        Duration exp = resolveExpiry(expiry);
        
        log.debug("Generating presigned PUT URL for MinIO object: bucket={}, key={}, expiry={}s, contentType={}",
                b, object, exp.getSeconds(), contentType);
        
        try {
            // Note: MinIO presigned PUT typically does not bind Content-Type unless extra constraints are used.
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .bucket(b)
                    .object(object)
                    .method(Method.PUT)
                    .expiry((int) exp.getSeconds())
                    .build());
            URL result = new URL(url);
            
            log.info("Successfully generated presigned PUT URL for MinIO: bucket={}, key={}, expiry={}s",
                    b, object, exp.getSeconds());
            return result;
        } catch (Exception e) {
            throw new RuntimeException("MinIO presign PUT failed for key=" + object, e);
        }
    }
    
    // endregion
    
    // region Policy-aware Helpers
    
    @Override
    public StoredObject putAuto(String bucket, String basePath, String group, byte[] data, String originalFilename) {
        String b = resolveBucket(bucket);
        
        log.debug("MinIO putAuto called: bucket={}, basePath={}, group={}, originalFilename={}, size={}",
                b, basePath, group, originalFilename, (data == null ? 0 : data.length));
        
        try {
            StoredObject stored = doUploadBytes(FileStorageProvider.MINIO.name(), b, basePath, group, data, originalFilename);
            
            log.info("Successfully uploaded object to MinIO: bucket={}, fullKey={}, size={}",
                    b, stored.getFullKey(), stored.getSize());
            
            stored.setOriginalFilename(originalFilename);
            return stored;
        } catch (Exception e) {
            log.error("MinIO putAuto failed: bucket={}, basePath={}, group={}, originalFilename={}",
                    bucket, basePath, group, originalFilename);
            throw new RuntimeException("MinIO putAuto failed: " + e.getMessage(), e);
        }
    }
    
    @Override
    public StoredObject putAutoStream(String bucket, String basePath, String group, InputStream inputStream, long size, String originalFilename) {
        String b = resolveBucket(bucket);
        
        log.debug("MinIO putAutoStream called: bucket={}, basePath={}, group={}, originalFilename={}, sizeHint={}",
                b, basePath, group, originalFilename, (size >= 0 ? size : "unknown"));
        
        try {
            StoredObject stored = doUploadStream(
                    FileStorageProvider.MINIO.name(),
                    b, basePath, group, inputStream, size, originalFilename
            );
            
            log.info("Successfully uploaded object (stream) to MinIO: bucket={}, fullKey={}, size={}",
                    b, stored.getFullKey(), stored.getSize());
            
            stored.setOriginalFilename(originalFilename);
            return stored;
        } catch (Exception e) {
            log.error("MinIO putAutoStream failed: bucket={}, basePath={}, group={}, originalFilename={}",
                    bucket, basePath, group, originalFilename, e);
            throw new RuntimeException("MinIO putAutoStream failed: " + e.getMessage(), e);
        }
    }

    @Override
    public URL presignPut(String bucket, String key, String group, Duration expiry, String contentType) {
        String b = resolveBucket(bucket);
        // Validate + build names/keys
        final PreparedUpload pu = prepareUpload(key, contentType, group, null);
        String object = pu.fullKey();
        Duration exp = resolveExpiry(expiry);

        log.debug("Generating presigned PUT URL for MinIO object: bucket={}, key={}, group={}, expiry={}s, contentType={}",
                b, object, group, exp.getSeconds(), contentType);

        try {
            // Note: MinIO presigned PUT typically does not bind Content-Type unless extra constraints are used.
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .bucket(b)
                    .object(object)
                    .method(Method.PUT)
                    .expiry((int) exp.getSeconds())
                    .build());
            URL result = new URL(url);

            log.info("Successfully generated presigned PUT URL for MinIO: bucket={}, key={}, group={}, expiry={}s",
                    b, object, group, exp.getSeconds());
            return result;
        } catch (Exception e) {
            throw new RuntimeException("MinIO presign PUT failed for key=" + object, e);
        }
    }

    // endregion
    
    // region Internals
    
    private MinioClient buildClient(FileStorageProperties.Storage c) {
        OkHttpClient http = new OkHttpClient.Builder()
                .connectTimeout(nonNull(c.getTimeouts().getConnect()))
                .readTimeout(nonNull(c.getTimeouts().getRead()))
                .writeTimeout(nonNull(c.getTimeouts().getWrite()))
                .callTimeout(nonNull(c.getTimeouts().getCall()))
                .build();
        
        log.info("Building MinioClient for endpoint={}", c.getEndpoint());
        return MinioClient.builder()
                .httpClient(http)
                .endpoint(Objects.requireNonNull(c.getEndpoint(), "endpoint"))
                .credentials(c.getAccessKey(), c.getSecretKey())
                .build();
    }
    
    private void ensureBucket(String bucket) {
        try {
            createBucket(bucket);
        } catch (Exception e) {
            throw new RuntimeException("MinIO ensureBucket failed: " + bucket, e);
        }
    }
    
    private boolean isVersioningEnabled(String bucket) {
        try {
            VersioningConfiguration config = client.getBucketVersioning(
                    GetBucketVersioningArgs.builder().bucket(bucket).build()
            );
            VersioningConfiguration.Status status = config == null ? VersioningConfiguration.Status.OFF : config.status();
            return VersioningConfiguration.Status.ENABLED.equals(status);
        } catch (Exception e) {
            throw new RuntimeException("Failed to read bucket versioning: " + bucket, e);
        }
    }
    
    private boolean isLatest(boolean isVersioningEnabled, Item item) {
        return !isVersioningEnabled || item.isLatest();
    }
    
    private List<Item> getItems(String resolvedBucket, String prefix, boolean recursive, boolean excludeDirectories)
            throws ErrorResponseException, InsufficientDataException, InternalException, InvalidKeyException,
            InvalidResponseException, IOException, NoSuchAlgorithmException, ServerException, XmlParserException {
        List<Item> items = new ArrayList<>();
        
        boolean isVersioningEnabled = isVersioningEnabled(resolvedBucket);
        Iterable<Result<Item>> results = client.listObjects(ListObjectsArgs.builder()
                .bucket(resolvedBucket)
                .prefix(prefix)
                .recursive(recursive)
                .build());
        
        for (Result<Item> r : results) {
            Item it = r.get();
            if (excludeDirectories && it.isDir()) {
                continue;
            }
            if (isLatest(isVersioningEnabled, it)) {
                items.add(it);
            }
        }
        
        return items;
    }
    
    // endregion
}
