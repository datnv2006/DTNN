package com.fis.file.compat;

import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Presigned URL và object lớn — hai chỗ lệch pha nhiều nhất giữa MinIO, AWS S3 và Ceph RGW.
 *
 * <p><b>Presigned URL phải kiểm bằng HTTP thật.</b> Sinh ra được một {@link URL} không chứng minh
 * gì: chữ ký chỉ sai khi phía server verify. Khác biệt về region dùng khi ký, path-style, hay
 * {@code rgw_dns_name} đều chỉ lộ ra ở bước gọi thật.</p>
 *
 * <p><b>Về header checksum:</b> {@code awssdk 2.38.x} tự thêm {@code x-amz-checksum-*} vào
 * PutObject. Không có test riêng cho việc đó — nếu RGW của cụm từ chối header này thì MỌI test
 * {@code put} trong {@link ObjectOpsCompatTest} sẽ đỏ, đó đã là tín hiệu đủ rõ. Viết thêm test
 * soi header sẽ phải chọc vào nội bộ SDK mà không thêm thông tin gì.</p>
 *
 * @since 22/08/2026
 */
@DisplayName("Tương thích S3: presigned URL và object lớn")
@EnabledIfEnvironmentVariable(named = "COMPAT_ENDPOINT", matches = ".+")
class PresignCompatTest {

    private static FileStorageService svc;
    private static String bucket;
    private static HttpClient http;

    @BeforeAll
    static void setUp() {
        svc = CompatSupport.service();
        bucket = CompatSupport.bucket();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Test
    @DisplayName("presignGet: tải được đúng nội dung bằng HTTP GET không kèm credential")
    void presignGet_tai_duoc_bang_http() throws Exception {
        byte[] data = CompatSupport.bytes(4096);
        StoredObject stored = svc.put(bucket, CompatSupport.BASE_PATH,
                CompatSupport.key("presign-get.bin"), data, "application/octet-stream");

        URL url = svc.presignGet(bucket, stored.getFullKey(), null, Duration.ofMinutes(5));
        assertThat(url).isNotNull();

        HttpResponse<byte[]> res = http.send(
                HttpRequest.newBuilder(URI.create(url.toString())).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());

        assertThat(res.statusCode())
                .as("presignGet trả HTTP %d, body: %s", res.statusCode(),
                        new String(res.body()).substring(0, Math.min(300, res.body().length)))
                .isEqualTo(200);
        assertThat(res.body()).isEqualTo(data);

        svc.delete(bucket, stored.getFullKey(), null);
    }

    @Test
    @DisplayName("presignPut: upload được bằng HTTP PUT, đọc lại đúng nội dung")
    void presignPut_upload_duoc_bang_http() throws Exception {
        String key = CompatSupport.BASE_PATH + "/" + CompatSupport.key("presign-put.bin");
        byte[] data = CompatSupport.bytes(3000);

        URL url = svc.presignPut(bucket, key, Duration.ofMinutes(5), "application/octet-stream");
        assertThat(url).isNotNull();

        HttpResponse<String> res = http.send(
                HttpRequest.newBuilder(URI.create(url.toString()))
                        .header("Content-Type", "application/octet-stream")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(data)).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode())
                .as("presignPut trả HTTP %d, body: %s", res.statusCode(), res.body())
                .isIn(200, 204);
        assertThat(svc.get(bucket, key, null)).isEqualTo(data);

        svc.delete(bucket, key, null);
    }

    @Test
    @DisplayName("object 8MB round-trip nguyên vẹn, etag không rỗng")
    void object_lon_roundtrip_nguyen_ven() {
        // CỐ Ý không assert định dạng etag. Client MinIO tự chia multipart trên ~5MB (etag dạng
        // "<hex>-<n>"), còn S3Client đồng bộ của AWS SDK gửi một PUT duy nhất (etag = MD5). Khác
        // biệt đó là thật và hợp lệ ở cả hai phía — chốt định dạng etag sẽ tạo test đỏ giả.
        byte[] data = CompatSupport.bytes(8 * 1024 * 1024);
        StoredObject stored = svc.put(bucket, CompatSupport.BASE_PATH,
                CompatSupport.key("large.bin"), data, "application/octet-stream");

        assertThat(stored.getEtag()).isNotBlank();
        assertThat(svc.get(bucket, stored.getFullKey(), null)).isEqualTo(data);

        svc.delete(bucket, stored.getFullKey(), null);
    }
}
