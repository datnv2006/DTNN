package com.fis.file.compat;

import com.fis.file.model.ObjectIdentifier;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Thao tác object cơ bản — chạy được trên cả 3 provider. Xem {@link CompatSupport} để biết vì sao
 * cần chạy 3 lần và cách bật.
 *
 * @since 22/08/2026
 */
@DisplayName("Tương thích S3: thao tác object")
@EnabledIfEnvironmentVariable(named = "COMPAT_ENDPOINT", matches = ".+")
class ObjectOpsCompatTest {

    private static FileStorageService svc;
    private static String bucket;

    @BeforeAll
    static void setUp() {
        svc = CompatSupport.service();
        bucket = CompatSupport.bucket();
    }

    @Test
    @DisplayName("put -> get -> delete trả lại đúng byte đã ghi")
    void put_get_delete_dung_byte() {
        String key = CompatSupport.key("basic.bin");
        byte[] data = CompatSupport.bytes(2048);

        StoredObject stored = svc.put(bucket, CompatSupport.BASE_PATH, key, data, "application/octet-stream");
        assertThat(stored.getFullKey()).endsWith(key);

        assertThat(svc.get(bucket, stored.getFullKey(), null)).isEqualTo(data);
        assertThat(svc.exists(bucket, stored.getFullKey(), null)).isTrue();

        svc.delete(bucket, stored.getFullKey(), null);
        assertThat(svc.exists(bucket, stored.getFullKey(), null)).isFalse();
    }

    @Test
    @DisplayName("putStream -> getStream giữ nguyên nội dung")
    void putStream_getStream_giu_nguyen() throws Exception {
        String key = CompatSupport.key("stream.bin");
        byte[] data = CompatSupport.bytes(64 * 1024);

        StoredObject stored = svc.putStream(bucket, CompatSupport.BASE_PATH, key,
                new ByteArrayInputStream(data), data.length, "application/octet-stream");

        try (InputStream in = svc.getStream(bucket, stored.getFullKey(), null)) {
            assertThat(in.readAllBytes()).isEqualTo(data);
        }
        svc.delete(bucket, stored.getFullKey(), null);
    }

    @Test
    @DisplayName("key chứa tiếng Việt và dấu cách vẫn ghi/đọc được")
    void key_tieng_viet_van_hoat_dong() {
        // Tên file người dùng đặt trong DTNN gần như luôn có dấu; nếu provider nào ký/encode khác
        // nhau thì đây là chỗ vỡ đầu tiên và rất khó lần ra từ log.
        String key = CompatSupport.key("Đơn nhập hàng số 12 (bản chính).pdf");
        byte[] data = "nội dung tiếng Việt".getBytes(StandardCharsets.UTF_8);

        StoredObject stored = svc.put(bucket, CompatSupport.BASE_PATH, key, data, "application/pdf");
        assertThat(svc.get(bucket, stored.getFullKey(), null)).isEqualTo(data);
        svc.delete(bucket, stored.getFullKey(), null);
    }

    @Test
    @DisplayName("list theo prefix thấy đúng object vừa ghi")
    void list_theo_prefix() {
        String key = CompatSupport.key("listed.txt");
        StoredObject stored = svc.put(bucket, CompatSupport.BASE_PATH, key, "x".getBytes(), "text/plain");

        List<String> keys = svc.list(bucket, CompatSupport.BASE_PATH, true, true);
        assertThat(keys).contains(stored.getFullKey());

        List<ObjectIdentifier> objs = svc.listObjects(bucket, CompatSupport.BASE_PATH, true, true);
        assertThat(objs).extracting(ObjectIdentifier::getKey).contains(stored.getFullKey());

        svc.delete(bucket, stored.getFullKey(), null);
    }

    @Test
    @DisplayName("copy trong cùng bucket ra bản sao giống hệt")
    void copy_cung_bucket() {
        byte[] data = CompatSupport.bytes(1024);
        StoredObject src = svc.put(bucket, CompatSupport.BASE_PATH, CompatSupport.key("src.bin"),
                data, "application/octet-stream");
        String dstKey = src.getFullKey() + ".copy";

        svc.copy(bucket, src.getFullKey(), null, bucket, dstKey);
        assertThat(svc.get(bucket, dstKey, null)).isEqualTo(data);

        svc.deleteAll(bucket, List.of(
                ObjectIdentifier.builder().key(src.getFullKey()).build(),
                ObjectIdentifier.builder().key(dstKey).build()));
        assertThat(svc.exists(bucket, src.getFullKey(), null)).isFalse();
        assertThat(svc.exists(bucket, dstKey, null)).isFalse();
    }

    @Test
    @DisplayName("putAuto gắn nhãn provider theo cấu hình, không hardcode S3")
    void putAuto_gan_nhan_provider_dung() {
        // Canh giữ sửa đổi ở S3FileStorage: trước đây hardcode FileStorageProvider.S3.name(), nên
        // upload qua provider CEPH bị báo nhãn "S3" — mà StoredObject trả ra REST API.
        StoredObject stored = svc.putAuto(bucket, CompatSupport.BASE_PATH, "nhan",
                CompatSupport.bytes(256), "nhan-provider.bin");

        assertThat(stored.getProvider()).isEqualTo(CompatSupport.provider().name());
        svc.delete(bucket, stored.getFullKey(), null);
    }

    @Test
    @DisplayName("createBucket trên bucket đã tồn tại KHÔNG được ném lỗi")
    void createBucket_tren_bucket_da_ton_tai_khong_nem_loi() {
        // bucketExists() rồi createBucket() là check-then-act, không nguyên tử. Nhiều service khởi
        // động cùng lúc thì cái chậm hơn nhận BucketAlreadyOwnedByYou; coi đó là lỗi là service
        // không boot được.
        assertThat(svc.bucketExists(bucket)).isTrue();
        assertThatCode(() -> svc.createBucket(bucket)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("bucketExists trả false cho bucket không tồn tại, không ném lỗi")
    void bucketExists_false_cho_bucket_khong_ton_tai() {
        assertThat(svc.bucketExists("khong-ton-tai-" + CompatSupport.key("b"))).isFalse();
    }
}
