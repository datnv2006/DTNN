package com.fis.file.service.impl;

import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.FileStorageProvider;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageService;
import com.fis.file.util.StorageUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Ceph RADOS Gateway (RGW) qua API S3.
 *
 * <p><b>Đây là bản sao ĐỘC LẬP của {@link S3FileStorage}, cố ý không kế thừa.</b> Lý do: production
 * chạy 100% MinIO, còn phía Ceph sắp có nhiều thay đổi chưa chốt (tên zonegroup, TLS, cách cấp
 * credential, bản Ceph của prod). Tách hẳn thì mọi thí nghiệm cho Ceph không có đường nào chạm vào
 * đường đang chạy thật — giống như {@code MinioFileStorage} và {@code S3FileStorage} độc lập với
 * nhau.</p>
 *
 * <p><b>Cái giá, và cách kiểm soát nó:</b> hai file trùng nhau phần lớn. Lệch nhau là chuyện sẽ
 * xảy ra, nên đừng dựa vào việc đọc code để phát hiện — dựa vào
 * {@code src/test/java/com/fis/file/compat}: chạy CÙNG bộ test đó với {@code COMPAT_PROVIDER=s3}
 * rồi {@code COMPAT_PROVIDER=ceph}, hai bên phải cho cùng kết quả. Đó là bộ dò lệch.</p>
 *
 * <p><b>2 hành vi PHẢI giữ đồng bộ với {@link S3FileStorage}</b> — là sửa lỗi tháng 08/2026, đúng
 * cho cả AWS S3 lẫn RGW, nên sửa một bên thì phải sửa bên kia:</p>
 * <ol>
 *   <li>{@code bucketExists()} phân biệt 404 với các lỗi khác — HeadBucket vào bucket của user khác
 *       trả 403, và sai endpoint/credential không được biến thành "bucket không tồn tại".</li>
 *   <li>{@code createBucket()} coi {@code BucketAlreadyOwnedByYou}/{@code BucketAlreadyExists} là
 *       thành công — check-then-act không nguyên tử, nhiều service khởi động cùng lúc sẽ đua.</li>
 * </ol>
 *
 * <p><b>2 khác biệt CÓ CHỦ ĐÍCH so với {@link S3FileStorage}</b> — đừng "sửa cho giống":</p>
 * <ol>
 *   <li>LocationConstraint gửi <b>dạng chuỗi</b>, không qua {@code BucketLocationConstraint}. Enum
 *       đó chỉ liệt kê region của AWS, còn RGW đòi giá trị này là <i>tên zonegroup</i> (vd
 *       {@code dtnn-hn}); chuỗi ngoài enum sẽ thành {@code UNKNOWN_TO_SDK_VERSION}.
 *       {@code S3FileStorage} cố ý vẫn dùng enum vì đó là dạng đúng cho AWS.</li>
 *   <li>{@code path-style} mặc định <b>bật</b> (qua
 *       {@link com.fis.file.constants.FileStorageProvider#CEPH}), vì RGW chỉ hiểu virtual-host style
 *       khi cụm có wildcard DNS và đã đặt {@code rgw_dns_name}.</li>
 * </ol>
 *
 * @author Phuc Vu Minh
 * @since 22/08/2026
 */
@Slf4j
public class CephFileStorage implements FileStorageService {
    
    private final S3Client s3;
    private final S3Presigner presigner;
    private final FileStorageProperties.Storage cfg;
    
    public CephFileStorage(FileStorageProperties.Storage cfg) {
        this.cfg = Objects.requireNonNull(cfg, "cfg");
        this.s3 = buildClient(cfg);
        this.presigner = buildPresigner(cfg);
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
            return s3.listBuckets().buckets().stream().map(Bucket::name).toList();
        } catch (S3Exception e) {
            log.warn("Ceph RGW listBuckets failed: {}", e.awsErrorDetails() != null ? e.awsErrorDetails().errorMessage() : e.getMessage());
            return new ArrayList<>();
        }
    }
    
    /**
     * {@inheritDoc}
     *
     * <p>CỐ Ý không nuốt mọi lỗi thành {@code false}. Trên Ceph RGW, {@code HeadBucket} vào bucket
     * thuộc user khác trả <b>403</b> chứ không phải 404; sai endpoint hoặc sai credential cũng ném
     * {@code S3Exception}. Gộp tất cả thành "bucket không tồn tại" khiến bước tạo bucket sau đó
     * thất bại với thông báo lệch hoàn toàn nguyên nhân thật.</p>
     */
    @Override
    public boolean bucketExists(String bucket) {
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            return true;
        } catch (NoSuchBucketException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw new RuntimeException("Ceph RGW headBucket failed: bucket=" + bucket
                    + ", httpStatus=" + e.statusCode() + " (không kết luận được bucket có tồn tại"
                    + " hay không — kiểm endpoint/credential/quyền)", e);
        }
    }
    
    /**
     * {@inheritDoc}
     *
     * <p>Hai điểm cần giữ nguyên khi sửa về sau:</p>
     * <ol>
     *   <li><b>LocationConstraint gửi dạng chuỗi</b>, không qua {@code BucketLocationConstraint}.
     *       Enum đó chỉ liệt kê region của AWS; Ceph RGW đòi giá trị này là <i>tên zonegroup</i>
     *       (vd {@code dtnn-hn}) — chuỗi ngoài enum sẽ thành {@code UNKNOWN_TO_SDK_VERSION} và
     *       request gửi đi sai giá trị.</li>
     *   <li><b>Bucket đã tồn tại không phải lỗi.</b> {@code bucketExists()} rồi {@code createBucket()}
     *       là check-then-act, KHÔNG nguyên tử: nhiều service khởi động cùng lúc trên cùng bucket
     *       thì chỉ một cái thắng, các cái còn lại nhận {@code BucketAlreadyOwnedByYou} và sẽ
     *       không boot được nếu coi đó là lỗi.</li>
     * </ol>
     */
    @Override
    public void createBucket(String bucket) {
        try {
            if (!bucketExists(bucket)) {
                CreateBucketRequest.Builder b = CreateBucketRequest.builder().bucket(bucket);
                // us-east-1 requires no location constraint
                if (!FileStorageProperties.DEFAULT_S3_REGION.equalsIgnoreCase(cfg.getRegion())) {
                    b = b.createBucketConfiguration(CreateBucketConfiguration.builder()
                            .locationConstraint(cfg.getRegion())
                            .build());
                }
                s3.createBucket(b.build());
                s3.waiter().waitUntilBucketExists(HeadBucketRequest.builder().bucket(bucket).build());
                log.info("Created Ceph RGW bucket: {}", bucket);
            } else {
                log.debug("Bucket already exists: {}", bucket);
            }
        } catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException e) {
            log.debug("Bucket {} đã tồn tại (tranh chấp lúc khởi động), bỏ qua", bucket);
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW createBucket failed: " + bucket, e);
        }
    }
    
    @Override
    public void removeBucket(String bucket) {
        try {
            s3.deleteBucket(DeleteBucketRequest.builder().bucket(bucket).build());
            log.info("Removed Ceph RGW bucket: {}", bucket);
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW removeBucket failed: " + bucket, e);
        }
    }
    
    // endregion
    
    // region Objects
    
    @Override
    public boolean exists(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Ceph RGW exists check: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            HeadObjectRequest.Builder builder = HeadObjectRequest.builder().bucket(b).key(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            s3.headObject(builder.build());
            log.info("Object exists in Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
            return true;
        } catch (S3Exception e) {
            log.warn("Object does not exist or cannot be accessed in Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
            return false;
        }
    }
    
    @Override
    public StoredObject uploadFile(String bucket, String basePath, String key, String filePath, String contentType) {
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        log.debug("Uploading file to Ceph RGW: bucket={}, object={}, file={}, contentType={}", b, object, filePath, contentType);
        try {
            PutObjectRequest.Builder pb = PutObjectRequest.builder().bucket(b).key(object);
            if (contentType != null) {
                pb = pb.contentType(contentType);
            }
            PutObjectResponse response = s3.putObject(pb.build(), Paths.get(filePath));
            log.info("Successfully uploaded file: bucket={}, object={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(-1)
                    .etag(response.eTag())
                    .versionId(response.versionId())
                    .build();
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW uploadFile failed: " + object, e);
        }
    }
    
    @Override
    public StoredObject put(String bucket, String basePath, String key, byte[] data, String contentType) {
        Objects.requireNonNull(data, "Argument 'data' must not be null");
        
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        
        log.debug("Putting object to Ceph RGW: bucket={}, key={}, size={}, contentType={}", b, object, data.length, contentType);
        try {
            PutObjectRequest.Builder pb = PutObjectRequest.builder().bucket(b).key(object);
            if (contentType != null) {
                pb = pb.contentType(contentType);
            }
            PutObjectResponse response = s3.putObject(pb.build(), RequestBody.fromBytes(data));
            log.info("Successfully put object to Ceph RGW: bucket={}, key={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(-1)
                    .etag(response.eTag())
                    .versionId(response.versionId())
                    .build();
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW put failed: " + object, e);
        }
    }
    
    @Override
    public StoredObject putStream(String bucket, String basePath, String key, InputStream inputStream, long size, String contentType) {
        String b = resolveBucket(bucket);
        String object = fullKey(basePath, key);
        log.debug("Uploading stream to Ceph RGW: bucket={}, key={}, sizeHint={}, contentType={}", b, object, (size >= 0 ? size : "unknown"), contentType);
        try {
            PutObjectRequest.Builder pb = PutObjectRequest.builder().bucket(b).key(object);
            if (contentType != null) {
                pb = pb.contentType(contentType);
            }
            
            PutObjectResponse response;
            if (size >= 0) {
                response = s3.putObject(pb.build(), RequestBody.fromInputStream(inputStream, size));
            } else {
                response = s3.putObject(pb.build(), RequestBody.fromBytes(inputStream.readAllBytes()));
            }
            
            log.info("Successfully uploaded stream to Ceph RGW: bucket={}, key={}", b, object);
            
            return StoredObject.builder()
                    .bucket(b)
                    .basePath(basePath)
                    .key(key)
                    .fullKey(object)
                    .contentType(contentType)
                    .checksum(response.checksumSHA256())
                    .size(size)
                    .etag(response.eTag())
                    .versionId(response.versionId())
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("Ceph RGW putStream failed: " + object, e);
        }
    }
    
    /**
     * {@inheritDoc}
     *
     * <p>Trả {@code null} khi object không tồn tại là hợp đồng của {@link FileStorageService#get} — nơi gọi
     * (DocumentServiceImpl, WfDraftServiceImpl, DocTemplateRenderServiceImpl...) phân biệt "không có tệp" với
     * "tệp rỗng 0 byte" bằng chính {@code null}; trả mảng rỗng là đổi nghĩa.</p>
     */
    @Override
    @SuppressWarnings("java:S1168")
    public byte[] get(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Downloading object from Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            GetObjectRequest.Builder builder = GetObjectRequest.builder().bucket(b).key(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            ResponseBytes<GetObjectResponse> resp = s3.getObjectAsBytes(builder.build());
            byte[] out = resp.asByteArray();
            log.info("Successfully downloaded object from Ceph RGW: bucket={}, key={}, versionId={}, size={} bytes", b, object, versionId, out.length);
            return out;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                log.warn("Object not found in Ceph RGW: bucket={}, key={}", b, object);
                return null;
            }
            throw new RuntimeException("Ceph RGW get failed: " + object, e);
        }
    }
    
    @Override
    public InputStream getStream(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Opening stream from Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            GetObjectRequest.Builder builder = GetObjectRequest.builder().bucket(b).key(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            InputStream stream = s3.getObject(builder.build());
            log.info("Successfully opened stream from Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
            return stream;
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW getStream failed: " + object, e);
        }
    }
    
    @Override
    public void delete(String bucket, String key, String versionId) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        log.debug("Deleting object from Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
        try {
            DeleteObjectRequest.Builder builder = DeleteObjectRequest.builder().bucket(b).key(object);
            if (StringUtils.hasText(versionId)) {
                builder.versionId(versionId);
            }
            
            s3.deleteObject(builder.build());
            log.info("Successfully deleted object from Ceph RGW: bucket={}, key={}, versionId={}", b, object, versionId);
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW delete failed: " + object, e);
        }
    }
    
    @Override
    public void deleteAll(String bucket, List<com.fis.file.model.ObjectIdentifier> objects) {
        if (objects == null || objects.isEmpty()) {
            log.debug("Ceph RGW deleteAll called with empty object list.");
            return;
        }
        String b = resolveBucket(bucket);
        log.debug("Deleting multiple objects from Ceph RGW: bucket={}, count={}", b, objects.size());
        try {
            List<ObjectIdentifier> list = objects.stream()
                    .map(obj -> {
                        ObjectIdentifier.Builder builder = ObjectIdentifier.builder().key(StorageUtils.normalizeKey(obj.getKey()));
                        if (StringUtils.hasText(obj.getVersionId())) {
                            builder.versionId(obj.getVersionId());
                        }
                        return builder.build();
                    })
                    .toList();
            s3.deleteObjects(DeleteObjectsRequest.builder()
                    .bucket(b)
                    .delete(d -> d.objects(list))
                    .build());
            log.info("Successfully deleted {} objects from Ceph RGW: bucket={}", objects.size(), b);
        } catch (S3Exception e) {
            log.error("Failed to delete objects from Ceph RGW: bucket={}, keysCount={}", b, objects.size(), e);
        }
    }
    
    @Override
    public List<String> list(String bucket, String prefix, boolean recursive, boolean excludeDirectories) {
        String b = resolveBucket(bucket);
        String dir = StorageUtils.normalizeKey(prefix);
        
        log.debug("Listing objects key from Ceph RGW: bucket={}, prefix={}, recursive={}, excludeDirectories={}",
                b, dir, recursive, excludeDirectories);
        
        List<String> out = new ArrayList<>();
        try {
            List<S3Object> items = getItems(b, dir, recursive, excludeDirectories);
            for (S3Object item : items) {
                out.add(item.key());
            }
            
            log.info("Listed {} objects key under bucket={} prefix={}", out.size(), b, dir);
        } catch (S3Exception e) {
            log.error("Failed to list objects key: bucket={}, prefix={}", b, dir, e);
        }
        return out;
    }
    
    @Override
    public List<com.fis.file.model.ObjectIdentifier> listObjects(String bucket, String prefix, boolean recursive, boolean excludeDirectories) {
        String b = resolveBucket(bucket);
        String pfx = StorageUtils.normalizeKey(prefix);
        
        log.debug("Listing objects from Ceph RGW: bucket={}, prefix={}, recursive={}, excludeDirectories={}",
                b, pfx, recursive, excludeDirectories);
        
        try {
            // If bucket has versioning, prefer listing latest versions; otherwise list plain objects.
            final boolean versioning = isVersioningEnabled(b);
            final List<com.fis.file.model.ObjectIdentifier> result = versioning
                    ? listVersionedObjects(b, pfx, recursive, excludeDirectories)
                    : listUnversionedObjects(b, pfx, recursive, excludeDirectories);
            
            log.info("Listed {} objects under bucket={} prefix={}", result.size(), b, pfx);
            return result;
        } catch (S3Exception e) {
            log.error("Failed to list objects: bucket={}, prefix={}", b, pfx, e);
            return new ArrayList<>();
        }
    }
    
    @Override
    public void copy(String sourceBucket, String sourceKey, String sourceVersionId, String targetBucket, String targetKey) {
        String srcB = resolveBucket(sourceBucket);
        String dstB = resolveBucket(targetBucket);
        String srcObject = StorageUtils.normalizeKey(sourceKey);
        String dstObject = StorageUtils.normalizeKey(targetKey);
        
        log.debug("Copying object from Ceph RGW: sourceBucket={}, sourceKey={}, sourceVersionId={}, targetBucket={}, targetKey={}",
                srcB, srcObject, sourceVersionId, dstB, dstObject);
        
        try {
            CopyObjectRequest.Builder builder = CopyObjectRequest.builder()
                    .sourceBucket(srcB)
                    .sourceKey(srcObject)
                    .destinationBucket(dstB)
                    .destinationKey(dstObject);
            if (StringUtils.hasText(sourceVersionId)) {
                builder.sourceVersionId(sourceVersionId);
            }
            
            s3.copyObject(builder.build());
            log.info("Successfully copied object in Ceph RGW: {}:{} -> {}:{}", srcB, srcObject, dstB, dstObject);
        } catch (S3Exception e) {
            throw new RuntimeException("Ceph RGW copy failed: " + e.getMessage(), e);
        }
    }
    
    // endregion
    
    // region Pre-signed URLs
    
    @Override
    public URL presignGet(String bucket, String key, String versionId, Duration expiry) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        Duration exp = resolveExpiry(expiry);
        
        log.debug("Generating presigned GET URL for Ceph RGW object: bucket={}, key={}, versionId={}, expiry={}",
                b, object, versionId, exp);
        
        try {
            PresignedGetObjectRequest p = presigner.presignGetObject(r -> r
                    .signatureDuration(exp)
                    .getObjectRequest(g -> {
                        g.bucket(b).key(object);
                        if (StringUtils.hasText(versionId)) {
                            g.versionId(versionId);
                        }
                    }));
            URL result = p.url();
            log.info("Successfully generated presigned GET URL for Ceph RGW: bucket={}, key={}, versionId={}, expiry={}s",
                    b, object, versionId, exp.getSeconds());
            
            return result;
        } catch (Exception e) {
            throw new RuntimeException("Ceph RGW presign GET failed for key=" + object, e);
        }
    }
    
    @Override
    public URL presignPut(String bucket, String key, Duration expiry, String contentType) {
        String b = resolveBucket(bucket);
        String object = StorageUtils.normalizeKey(key);
        Duration exp = resolveExpiry(expiry);
        
        log.debug("Generating presigned PUT URL for Ceph RGW object: bucket={}, key={}, expiry={}s, contentType={}",
                b, object, exp.getSeconds(), contentType);
        
        try {
            PresignedPutObjectRequest p = presigner.presignPutObject(pr -> pr
                    .signatureDuration(exp)
                    .putObjectRequest(or -> {
                        or.bucket(b).key(object);
                        if (contentType != null) {
                            or.contentType(contentType);
                        }
                    })
            );
            URL result = p.url();
            
            log.info("Successfully generated presigned PUT URL for Ceph RGW: bucket={}, key={}, expiry={}s",
                    b, object, exp.getSeconds());
            return result;
        } catch (Exception e) {
            throw new RuntimeException("Ceph RGW presign PUT failed for key=" + object, e);
        }
    }
    
    // endregion
    
    // region Policy-aware Helpers
    
    @Override
    public StoredObject putAuto(String bucket, String basePath, String group, byte[] data, String originalFilename) {
        String b = resolveBucket(bucket);
        
        log.debug("Ceph RGW putAuto called: bucket={}, basePath={}, group={}, originalFilename={}, size={}",
                b, basePath, group, originalFilename, (data == null ? 0 : data.length));
        
        try {
            // Nhãn lấy từ cấu hình, KHÔNG hardcode S3: class này phục vụ cả provider CEPH, và
            // StoredObject.provider được trả ra REST API qua FileStorageController.
            StoredObject stored = doUploadBytes(FileStorageProvider.CEPH.name(), b, basePath, group, data, originalFilename);
            
            log.info("Successfully uploaded object to Ceph RGW: bucket={}, fullKey={}, size={}",
                    b, stored.getFullKey(), stored.getSize());
            
            stored.setOriginalFilename(originalFilename);
            return stored;
        } catch (Exception e) {
            log.error("Ceph RGW putAuto failed: bucket={}, basePath={}, group={}, originalFilename={}",
                    bucket, basePath, group, originalFilename);
            throw new RuntimeException("Ceph RGW putAuto failed: " + e.getMessage(), e);
        }
    }
    
    @Override
    public StoredObject putAutoStream(String bucket, String basePath, String group, InputStream inputStream, long size, String originalFilename) {
        final String b = resolveBucket(bucket);
        
        log.debug("Ceph RGW putAutoStream called: bucket={}, basePath={}, group={}, originalFilename={}, sizeHint={}",
                b, basePath, group, originalFilename, (size >= 0 ? size : "unknown"));
        
        try {
            StoredObject stored = doUploadStream(
                    FileStorageProvider.CEPH.name(),
                    b, basePath, group, inputStream, size, originalFilename
            );
            
            log.info("Successfully uploaded object (stream) to Ceph RGW: bucket={}, fullKey={}, size={}",
                    b, stored.getFullKey(), stored.getSize());
            
            stored.setOriginalFilename(originalFilename);
            return stored;
        } catch (Exception e) {
            log.error("Ceph RGW putAutoStream failed: bucket={}, basePath={}, group={}, originalFilename={}",
                    bucket, basePath, group, originalFilename, e);
            throw new RuntimeException("Ceph RGW putAutoStream failed: " + e.getMessage(), e);
        }
    }

    @Override
    public URL presignPut(String bucket, String key, String group, Duration expiry, String contentType) {
        String b = resolveBucket(bucket);
        // Validate + build names/keys
        final PreparedUpload pu = prepareUpload(key, contentType, group, null);
        String object = pu.fullKey();
        Duration exp = resolveExpiry(expiry);

        log.debug("Generating presigned PUT URL for Ceph RGW object: bucket={}, key={}, group={}, expiry={}s, contentType={}",
                b, object, group, exp.getSeconds(), contentType);

        try {
            PresignedPutObjectRequest p = presigner.presignPutObject(pr -> pr
                    .signatureDuration(exp)
                    .putObjectRequest(or -> {
                        or.bucket(b).key(object);
                        if (contentType != null) {
                            or.contentType(contentType);
                        }
                    })
            );
            URL result = p.url();

            log.info("Successfully generated presigned PUT URL for Ceph RGW: bucket={}, key={}, group={}, expiry={}s",
                    b, object, group, exp.getSeconds());
            return result;
        } catch (Exception e) {
            throw new RuntimeException("Ceph RGW presign PUT failed for key=" + object, e);
        }
    }

    // endregion
    
    // region Internals
    
    private S3Client buildClient(FileStorageProperties.Storage c) {
        UrlConnectionHttpClient.Builder http = UrlConnectionHttpClient.builder()
                .connectionTimeout(nonNull(c.getTimeouts().getConnect()))
                .socketTimeout(nonNull(c.getTimeouts().getRead()));
        
        ClientOverrideConfiguration.Builder ov = ClientOverrideConfiguration.builder();
        if (c.getTimeouts().getCall() != null) {
            ov = ov.apiCallTimeout(c.getTimeouts().getCall());
        }
        
        S3ClientBuilder b = S3Client.builder()
                .region(Region.of(c.getRegion()))
                .httpClientBuilder(http)
                .overrideConfiguration(ov.build())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(c.resolvePathStyle())
                        .chunkedEncodingEnabled(c.isChunkedEncoding())
                        .build())
                .credentialsProvider(resolveAwsCredentials(c));
        
        if (StringUtils.hasText(c.getEndpoint())) {
            b = b.endpointOverride(URI.create(c.getEndpoint()));
        }
        
        log.info("Building S3Client for Ceph RGW: region={}, endpoint={}", c.getRegion(), c.getEndpoint());
        return b.build();
    }
    
    private AwsCredentialsProvider resolveAwsCredentials(FileStorageProperties.Storage c) {
        boolean hasStatic = StringUtils.hasText(c.getAccessKey()) && StringUtils.hasText(c.getSecretKey());
        if (!hasStatic) {
            return DefaultCredentialsProvider.builder().build();
        }
        if (StringUtils.hasText(c.getSessionToken())) {
            return () -> AwsSessionCredentials.create(c.getAccessKey(), c.getSecretKey(), c.getSessionToken());
        }
        return () -> AwsBasicCredentials.create(c.getAccessKey(), c.getSecretKey());
    }
    
    private S3Presigner buildPresigner(FileStorageProperties.Storage c) {
        S3Presigner.Builder b = S3Presigner.builder()
                .region(Region.of(c.getRegion()))
                .credentialsProvider(resolveAwsCredentials(c));
        if (StringUtils.hasText(c.getEndpoint())) {
            b = b.endpointOverride(URI.create(c.getEndpoint()));
        }
        return b.build();
    }
    
    private void ensureBucket(String bucket) {
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                createBucket(bucket);
            } else {
                throw e;
            }
        }
    }
    
    private boolean isVersioningEnabled(String bucket) {
        BucketVersioningStatus status = getVersioningStatus(bucket);
        return BucketVersioningStatus.ENABLED.equals(status);
    }
    
    private BucketVersioningStatus getVersioningStatus(String bucket) {
        try {
            GetBucketVersioningResponse resp = s3.getBucketVersioning(
                    GetBucketVersioningRequest.builder().bucket(bucket).build()
            );
            BucketVersioningStatus status = resp.status();
            if (status == null) {
                return BucketVersioningStatus.SUSPENDED;
            }
            return status;
        } catch (S3Exception e) {
            throw new RuntimeException("Failed to read Ceph RGW bucket versioning: " + bucket, e);
        }
    }
    
    private List<S3Object> getItems(String resolvedBucket, String prefix, boolean recursive, boolean excludeDirectories) {
        List<S3Object> items = new ArrayList<>();
        ListObjectsV2Request.Builder lb = ListObjectsV2Request.builder().bucket(resolvedBucket).prefix(prefix);
        if (!recursive) {
            lb = lb.delimiter("/");
        }
        String token = null;
        ListObjectsV2Response res;
        do {
            res = s3.listObjectsV2(lb.continuationToken(token).build());
            
            if (res.contents() != null) {
                for (S3Object obj : res.contents()) {
                    String key = obj.key();
                    if (excludeDirectories && key.endsWith("/")) {
                        continue;
                    }
                    items.add(obj);
                }
            }
            token = res.nextContinuationToken();
        } while (Boolean.TRUE.equals(res.isTruncated()));
        
        return items;
    }
    
    /**
     * List objects with versioning enabled and keep only latest versions.
     * <p>
     * Notes:<br>
     * - Uses request builder helper to avoid branching here.<br>
     * - Filters latest versions via streams to reduce nesting.<br>
     * - Falls back to unversioned listing if the provider returns no versions.
     * </p>
     */
    private List<com.fis.file.model.ObjectIdentifier> listVersionedObjects(
            String bucket, String dir, boolean recursive, boolean excludeDirectories) {
        List<com.fis.file.model.ObjectIdentifier> out = new ArrayList<>();
        String keyMarker = null;
        String versionIdMarker = null;
        
        while (true) {
            ListObjectVersionsResponse res = s3.listObjectVersions(
                    buildListObjectVersionsRequest(bucket, dir, recursive, keyMarker, versionIdMarker));
            
            // Collect only latest versions and optionally skip "directory" placeholders.
            out.addAll(toLatestIdentifiers(res.versions(), excludeDirectories));
            
            if (!Boolean.TRUE.equals(res.isTruncated())) {
                break;
            }
            keyMarker = res.nextKeyMarker();
            versionIdMarker = res.nextVersionIdMarker();
        }
        
        // Some S3-compatible stores may not return versions although versioning is enabled.
        return out.isEmpty()
                ? listUnversionedObjects(bucket, dir, recursive, excludeDirectories)
                : out;
    }
    
    /**
     * List objects for buckets without versioning (or as a fallback).
     */
    private List<com.fis.file.model.ObjectIdentifier> listUnversionedObjects(
            String bucket, String dir, boolean recursive, boolean excludeDirectories) {
        List<S3Object> items = getItems(bucket, dir, recursive, excludeDirectories);
        List<com.fis.file.model.ObjectIdentifier> out = new ArrayList<>(items.size());
        for (S3Object item : items) {
            if (includeKey(item.key(), excludeDirectories)) {
                out.add(toIdentifier(item.key(), null));
            }
        }
        return out;
    }
    
    /**
     * Build a ListObjectVersionsRequest with optional delimiter (non-recursive) and continuation markers.
     */
    private ListObjectVersionsRequest buildListObjectVersionsRequest(
            String bucket, String dir, boolean recursive, String keyMarker, String versionIdMarker) {
        ListObjectVersionsRequest.Builder rb = ListObjectVersionsRequest.builder()
                .bucket(bucket)
                .prefix(dir);
        
        if (!recursive) {
            rb = rb.delimiter("/");
        }
        return applyMarkers(rb, keyMarker, versionIdMarker).build();
    }
    
    /**
     * Convert only latest versions to ObjectIdentifier(s), skipping "directory" keys when requested.
     */
    private static List<com.fis.file.model.ObjectIdentifier> toLatestIdentifiers(
            List<ObjectVersion> versions, boolean excludeDirectories) {
        if (versions == null || versions.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        
        return versions.stream()
                .filter(ObjectVersion::isLatest)
                .filter(v -> includeKey(v.key(), excludeDirectories))
                .map(v -> toIdentifier(v.key(), v.versionId()))
                .toList();
    }
    
    /**
     * Apply continuation markers if present.
     */
    private static ListObjectVersionsRequest.Builder applyMarkers(
            ListObjectVersionsRequest.Builder rb, String keyMarker, String versionIdMarker) {
        if (keyMarker != null) {
            rb = rb.keyMarker(keyMarker);
        }
        if (versionIdMarker != null) {
            rb = rb.versionIdMarker(versionIdMarker);
        }
        return rb;
    }
    
    /**
     * Returns true if key should be included given the directory-exclusion flag.
     */
    private static boolean includeKey(String key, boolean excludeDirectories) {
        if (!excludeDirectories) {
            return true;
        }
        return key != null && !key.endsWith("/");
    }
    
    /**
     * Build an ObjectIdentifier.
     */
    private static com.fis.file.model.ObjectIdentifier toIdentifier(String key, String versionId) {
        return com.fis.file.model.ObjectIdentifier.builder()
                .key(key)
                .versionId(versionId)
                .build();
    }
    
    // endregion
}
