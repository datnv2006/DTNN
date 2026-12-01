package com.fis.file.config.properties;

import com.fis.file.constants.ChecksumAlgorithm;
import com.fis.file.constants.FileNameStrategy;
import com.fis.file.constants.FileStorageProvider;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;
import software.amazon.awssdk.regions.Region;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 07/09/2025
 */
@Data
@Validated
@Configuration
@ConfigurationProperties(prefix = "file")
public class FileStorageProperties {
    
    public static final String DEFAULT_S3_REGION = Region.US_EAST_1.toString();
    
    /**
     * Default storage id to expose as primary FileStorageService.
     */
    @NotBlank
    private String defaultStorage = "default";
    
    /**
     * Options for the REST controller.
     */
    private Controller controller = new Controller();
    
    /**
     * Options for global event publishing.
     */
    private Events events = new Events();
    
    /**
     * Storage map by id.
     */
    private Map<String, Storage> storages = new LinkedHashMap<>();
    
    @Data
    public static class Storage {
        /**
         * Provider: MINIO, S3 or CEPH.
         */
        private FileStorageProvider provider = FileStorageProvider.MINIO;
        
        /**
         * Endpoint (MinIO or S3-compatible). Leave blank for AWS S3 default endpoint.
         */
        private String endpoint;
        
        /**
         * Region for S3; optional for MinIO.
         */
        private String region = DEFAULT_S3_REGION;
        
        /**
         * Enable path-style access (S3-compatible).
         *
         * <p>Để {@code null} (không khai) thì lấy mặc định theo {@link #provider} qua
         * {@link #resolvePathStyle()} — xem {@link FileStorageProvider#isPathStyleByDefault()}.
         * Kiểu {@code Boolean} chứ không phải {@code boolean} là có chủ đích: cần phân biệt
         * "chưa khai" với "khai tường minh false", nếu không thì provider CEPH không thể có mặc
         * định riêng mà vẫn cho phép ghi đè.</p>
         */
        private Boolean pathStyle;
        
        /**
         * Whether to use AWS-chunked transfer encoding when uploading.
         * <p>
         * - true: SDK may stream without knowing Content-Length in advance.
         * - false: SDK sends Content-Length, avoids issues with proxy/S3-compatible backends.
         */
        private boolean chunkedEncoding = false;
        
        /**
         * Default bucket name. Optional: may be null/blank.
         * If omitted, caller must pass bucket when invoking the service.
         */
        private String bucket;
        
        /**
         * Optional prefix (logical folder), e.g. {@code uploads/}.
         */
        private String basePath = "";
        
        /**
         * Auto-create the default bucket on startup (only if bucket present).
         */
        private boolean createBucket = true;
        
        /**
         * Default expiry for pre-signed URLs.
         */
        private Duration presignExpiry = Duration.ofMinutes(15);
        
        /**
         * Access key.<br>
         * Blank => AWS DefaultCredentialsProvider.<br>
         * Required for MinIO.
         */
        private String accessKey = "";
        
        /**
         * Secret key.<br>
         * Blank => AWS DefaultCredentialsProvider.<br>
         * Required for MinIO.
         */
        private String secretKey = "";
        
        /**
         * Session token (STS).<br>
         * Optional for AWS temporary creds.<br>
         * Ignored for MinIO.
         */
        private String sessionToken = "";
        
        /**
         * HTTP timeouts.
         */
        private final Timeouts timeouts = new Timeouts();
        
        /**
         * Upload policy and file naming rules.
         */
        private final Upload upload = new Upload();
        
        /**
         * Path-style thực tế dùng khi dựng S3 client.
         *
         * <p>Cấu hình tường minh THẮNG mặc định của provider; không khai thì theo provider.</p>
         *
         * @return {@code true} nếu phải dùng path-style addressing
         * @since 22/08/2026
         */
        public boolean resolvePathStyle() {
            return pathStyle != null ? pathStyle : provider.isPathStyleByDefault();
        }
    }
    
    @Data
    public static class Timeouts {
        /**
         * Connection timeout.<br>
         * Default: 5s.
         */
        private Duration connect = Duration.ofSeconds(5);
        
        /**
         * Read timeout (server to client).<br>
         * Default: 30s.
         */
        private Duration read = Duration.ofSeconds(30);
        
        /**
         * Write timeout (client to server).<br>
         * Applies to MinIO/OkHttp only.<br>
         * Default: 30s.
         */
        private Duration write = Duration.ofSeconds(30);
        
        /**
         * Overall call timeout (connect + read/write).<br>
         * Default: 60s.
         */
        private Duration call = Duration.ofSeconds(60);
    }
    
    @Data
    public static class Upload {
        /**
         * Allowed MIME types. Wildcard supported, e.g. "image/*". Empty = no restriction.
         */
        private Set<String> allowedContentTypes = new LinkedHashSet<>();
        
        /**
         * Optional whitelist of file extensions (lowercase, without dot). Empty = no restriction.
         */
        private Set<String> allowedExtensions = new LinkedHashSet<>();
        
        /**
         * Normalize to ASCII (strip accents).
         */
        private boolean ascii = true;
        
        /**
         * Lower-case sanitized base name.
         */
        private boolean lowerCase = true;
        
        /**
         * Character used to replace invalid characters in the base name (default "_").
         */
        private String replacementChar = "_";
        
        /**
         * Max length of sanitized base name (without extension).
         */
        private int maxNameLength = 120;
        
        /**
         * Naming strategy.
         */
        private FileNameStrategy nameStrategy = FileNameStrategy.NAME_TIMESTAMP;
        
        /**
         * Pattern when nameStrategy=CUSTOM_PATTERN.
         * Supported tokens: {name}, {ext}, {uuid}, {uuidLast}, {timestamp}.
         */
        private String customPattern = "{name}_{uuidLast}_{timestamp}.{ext}";
        
        /**
         * Prepend a date folder to the object key.
         */
        private boolean useDatePath = true;
        
        /**
         * Date folder pattern, e.g. "yyyy/MM/dd".
         */
        private String datePathPattern = "yyyy/MM/dd";
        
        /**
         * Separator used between parts (e.g. name, uuid, timestamp). Default "_".
         */
        private String separator = "_";
        
        /**
         * Generate presigned GET URL and include it in the upload result.
         */
        private boolean returnPresignedOnUpload = false;
        
        /**
         * Expiry for the returned presigned URL; null => fall back to {@code presignExpiry}.
         */
        private Duration returnPresignedExpiry;
        
        /**
         * Checksum algorithm for uploaded/downloaded files.
         * <p>
         * - {@code NONE}: do not calculate checksum.<br>
         * - {@code SHA256}: more secure, recommended for integrity validation.<br>
         */
        private ChecksumAlgorithm checksumAlgorithm = ChecksumAlgorithm.NONE;
    }
    
    @Data
    public static class Controller {
        /**
         * Enable/disable the auto-registered REST controller.
         */
        private boolean enabled = false;
        
        /**
         * Base REST path.
         */
        @SuppressWarnings("java:S1075") // giá trị mặc định của base-path controller, đã cấu hình được
        private String basePath = "/file";
    }
    
    @Data
    public static class Events {
        /**
         * Publish an application event after each successful upload.
         * Default: false.
         */
        private boolean publishOnUpload = false;
    }
}
