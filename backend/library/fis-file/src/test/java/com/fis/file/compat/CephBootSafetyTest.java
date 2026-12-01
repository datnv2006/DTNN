package com.fis.file.compat;

import com.fis.file.config.FileStorageAutoConfig;
import com.fis.file.config.properties.FileStorageProperties;
import com.fis.file.constants.FileStorageProvider;
import com.fis.file.service.FileStorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Canh giữ lý do khối {@code ceph} trong {@code backend.yml} phải để {@code create-bucket: false}.
 *
 * <p>{@code S3FileStorage} GỌI MẠNG NGAY TRONG CONSTRUCTOR khi {@code createBucket=true}
 * ({@code ensureBucket()} → {@code headBucket}). Bean được dựng lúc khởi động, nên một storage trỏ
 * tới endpoint không tới được sẽ làm <b>cả service không boot</b> — dù storage đó không phải
 * {@code default-storage} và chưa ai dùng tới.</p>
 *
 * <p>Hai test dưới đây khoá cả hai chiều: {@code false} thì khởi tạo được, {@code true} thì chết.
 * Nếu sau này ai đổi khối {@code ceph} sang {@code create-bucket: true} cho tiện, test thứ hai là
 * bằng chứng sẵn có về hậu quả.</p>
 *
 * <p>KHÔNG cần mạng và KHÔNG bị gate bởi biến môi trường — chạy trong mọi lần {@code gradlew test}.</p>
 *
 * @since 22/08/2026
 */
@DisplayName("An toàn khởi động: storage ceph không được chặn boot")
class CephBootSafetyTest {

    /** Cổng 1 (tcpmux) trên loopback: chắc chắn không có gì lắng nghe -> refused ngay. */
    private static final String ENDPOINT_KHONG_TOI_DUOC = "http://127.0.0.1:1";

    private static Map<String, FileStorageService> dungServices(boolean createBucket) {
        FileStorageProperties.Storage cfg = new FileStorageProperties.Storage();
        cfg.setProvider(FileStorageProvider.CEPH);
        cfg.setEndpoint(ENDPOINT_KHONG_TOI_DUOC);
        cfg.setAccessKey("khoa-gia");
        cfg.setSecretKey("khoa-gia");
        cfg.setBucket("ims");
        cfg.setCreateBucket(createBucket);

        Map<String, FileStorageProperties.Storage> storages = new LinkedHashMap<>();
        storages.put("ceph", cfg);

        FileStorageProperties props = new FileStorageProperties();
        props.setDefaultStorage("ceph");
        props.setStorages(storages);

        return new FileStorageAutoConfig(props).fileStorageServices();
    }

    @Test
    @DisplayName("create-bucket=false: dựng bean được dù RGW không tới được")
    void create_bucket_false_thi_khong_chan_boot() {
        assertThatCode(() -> {
            Map<String, FileStorageService> services = dungServices(false);
            assertThat(services).containsKey("ceph");
            assertThat(services.get("ceph")).isNotNull();
        }).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("create-bucket=true: chết ngay khi dựng bean — đây là lý do phải để false")
    void create_bucket_true_thi_chan_boot() {
        assertThatThrownBy(() -> dungServices(true))
                .as("constructor phải ném lỗi khi không tới được endpoint; nếu test này đỏ nghĩa là"
                        + " hành vi đã đổi và có thể xem lại lựa chọn create-bucket trong backend.yml")
                .isInstanceOf(Throwable.class);
    }

    @Test
    @DisplayName("provider CEPH được ánh xạ sang CephFileStorage, KHÔNG phải S3FileStorage")
    void provider_ceph_anh_xa_dung() {
        // CEPH có implementation độc lập (xem javadoc CephFileStorage). Nếu ai gộp nó về
        // S3FileStorage cho gọn, test này báo ngay — việc tách là có chủ đích, không phải sơ suất.
        FileStorageService svc = dungServices(false).get("ceph");
        assertThat(svc.getClass().getSimpleName()).isEqualTo("CephFileStorage");
        assertThat(svc.getConfig().resolvePathStyle())
                .as("CEPH phải mặc định path-style=true khi cấu hình không khai")
                .isTrue();
    }
}
