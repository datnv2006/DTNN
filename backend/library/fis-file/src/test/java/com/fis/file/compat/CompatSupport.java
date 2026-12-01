package com.fis.file.compat;

import com.fis.file.config.FileStorageAutoConfig;
import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.FileStorageProvider;
import com.fis.file.service.FileStorageService;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hạ tầng cho bộ test tương thích S3 giữa các provider (MINIO / S3 / CEPH).
 *
 * <p><b>Vì sao bộ test này tồn tại:</b> production đang chạy 100% {@code provider: minio}, nên
 * {@code S3FileStorage} CHƯA TỪNG chạy thật. Khi chuyển sang Ceph RGW sẽ có hai loại lỗi trộn vào
 * nhau: lỗi của {@code S3FileStorage} và khác biệt thật của RGW. Chạy đúng bộ test này trên 3 cấu
 * hình để tách chúng ra:</p>
 * <ol>
 *   <li>{@code minio} trỏ MinIO — đường tham chiếu, đang chạy production</li>
 *   <li>{@code s3} trỏ CÙNG MinIO đó — mọi lỗi ở đây là bug {@code S3FileStorage}, không phải Ceph</li>
 *   <li>{@code ceph} trỏ RGW — phần còn lại mới là khác biệt của Ceph</li>
 * </ol>
 *
 * <p>Test bị bỏ qua khi không có {@code COMPAT_ENDPOINT}, nên {@code gradlew build} không cần
 * MinIO/Ceph nào đang chạy.</p>
 *
 * <p>Biến môi trường: {@code COMPAT_PROVIDER} (minio|s3|ceph), {@code COMPAT_ENDPOINT},
 * {@code COMPAT_ACCESS_KEY}, {@code COMPAT_SECRET_KEY}, {@code COMPAT_BUCKET} (mặc định
 * {@code ims}), {@code COMPAT_REGION} (mặc định {@code us-east-1}).</p>
 *
 * @since 22/08/2026
 */
final class CompatSupport {

    static final String STORAGE_ID = "compat";
    static final String BASE_PATH = "compat";

    private CompatSupport() {
    }

    static String env(String key, String fallback) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? fallback : v;
    }

    static FileStorageProvider provider() {
        return FileStorageProvider.valueOf(env("COMPAT_PROVIDER", "s3").toUpperCase());
    }

    static String bucket() {
        return env("COMPAT_BUCKET", "ims");
    }

    /**
     * Dựng service qua ĐÚNG {@link FileStorageAutoConfig} của production, không tự
     * {@code new S3FileStorage(...)}.
     *
     * <p>Chủ đích: bảng ánh xạ {@code provider -> implementation} nằm trong {@code switch} của
     * AutoConfig. Nếu test tự khởi tạo implementation thì nó không còn canh giữ được bảng đó, và
     * việc {@code CEPH} có trỏ đúng {@code S3FileStorage} hay không sẽ không ai kiểm.</p>
     */
    static FileStorageService service() {
        FileStorageProperties.Storage cfg = new FileStorageProperties.Storage();
        cfg.setProvider(provider());
        cfg.setEndpoint(env("COMPAT_ENDPOINT", null));
        cfg.setRegion(env("COMPAT_REGION", "us-east-1"));
        cfg.setAccessKey(env("COMPAT_ACCESS_KEY", ""));
        cfg.setSecretKey(env("COMPAT_SECRET_KEY", ""));
        cfg.setBucket(bucket());
        cfg.setBasePath(BASE_PATH);
        // COMPAT_PATH_STYLE cho phép GHI ĐÈ mặc định của provider — cần cho cấu hình "s3 trỏ
        // MinIO": provider S3 mặc định path-style=false (virtual-host), mà endpoint là IP nên
        // không có DNS wildcard. Không khai thì để null để resolvePathStyle() lấy theo provider.
        String pathStyle = env("COMPAT_PATH_STYLE", null);
        if (pathStyle != null) {
            cfg.setPathStyle(Boolean.parseBoolean(pathStyle));
        }
        // false: constructor sẽ gọi mạng nếu true — test phải tự chủ động gọi bucket API
        cfg.setCreateBucket(false);

        Map<String, FileStorageProperties.Storage> storages = new LinkedHashMap<>();
        storages.put(STORAGE_ID, cfg);

        FileStorageProperties props = new FileStorageProperties();
        props.setDefaultStorage(STORAGE_ID);
        props.setStorages(storages);

        return new FileStorageAutoConfig(props).fileStorageServices().get(STORAGE_ID);
    }

    /** Key duy nhất cho mỗi lần chạy để các lần chạy song song không đụng nhau. */
    static String key(String name) {
        return "it-" + UUID.randomUUID().toString().substring(0, 8) + "-" + name;
    }

    static byte[] bytes(int size) {
        byte[] b = new byte[size];
        for (int i = 0; i < size; i++) {
            b[i] = (byte) (i % 251);
        }
        return b;
    }
}
