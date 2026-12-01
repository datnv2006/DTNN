# Provider CEPH (Ceph RGW) — fis-file

Provider thứ 3 cạnh `MINIO` và `S3`, dùng cho Ceph RADOS Gateway (API S3). Thêm ngày 2026-08-22.

## Một provider, một implementation độc lập

```
MINIO -> MinioFileStorage    (SDK io.minio)
S3    -> S3FileStorage       (SDK AWS v2)
CEPH  -> CephFileStorage     (SDK AWS v2)   <- bản sao độc lập của S3FileStorage
```

`CephFileStorage` **cố ý không kế thừa** `S3FileStorage`, dù hai file gần giống nhau. Lý do:
production chạy 100% MinIO, còn phía Ceph còn nhiều thứ chưa chốt (tên zonegroup, TLS, cách cấp
credential, bản Ceph của prod). Tách hẳn thì thí nghiệm cho Ceph không có đường nào chạm vào đường
đang chạy thật.

Bảng ánh xạ ở `FileStorageAutoConfig.fileStorageServices()`; `switch` exhaustive trên enum nên thêm
provider mà quên nhánh là **lỗi biên dịch**.

### Hai file sẽ lệch nhau — dò bằng test, không bằng mắt

Đừng dựa vào đọc code để phát hiện lệch. Chạy **cùng** bộ test compat với `COMPAT_PROVIDER=s3` rồi
`COMPAT_PROVIDER=ceph`; hai bên phải cho cùng kết quả. Đó là bộ dò lệch.

**2 hành vi PHẢI giữ đồng bộ** giữa `S3FileStorage` và `CephFileStorage` — sửa lỗi 08/2026, đúng cho
cả AWS S3 lẫn RGW nên sửa một bên phải sửa bên kia:

1. `bucketExists()` phân biệt 404 với lỗi khác (HeadBucket vào bucket của user khác trả 403; sai
   endpoint/credential không được biến thành "bucket không tồn tại")
2. `createBucket()` coi `BucketAlreadyOwnedByYou`/`BucketAlreadyExists` là thành công (check-then-act
   không nguyên tử)

**2 khác biệt CÓ CHỦ ĐÍCH** — đừng "sửa cho giống":

1. `CephFileStorage` gửi LocationConstraint **dạng chuỗi** (RGW đòi tên zonegroup);
   `S3FileStorage` vẫn dùng `BucketLocationConstraint` vì đó là dạng đúng cho AWS
2. `path-style` mặc định **bật** cho CEPH (qua enum `FileStorageProvider`), tắt cho S3

Lưu ý về phạm vi cách ly: **820 dòng default method trong `FileStorageService`** (`putAuto`,
`doUploadBytes`, `prepareUpload`, `fullKey`, `resolveBucket`…) vẫn dùng chung cho cả 3 provider.
Tách class chỉ cách ly được 23 method abstract; sửa logic trong interface là đụng cả ba.

```yaml
file:
  storages:
    ceph:
      provider: ceph
      endpoint: ${CEPH_RGW_ENDPOINT:http://10.15.24.200:7480}
      region: ${CEPH_RGW_REGION:us-east-1}
      access-key: ${CEPH_RGW_ACCESS_KEY:...}
      secret-key: ${CEPH_RGW_SECRET_KEY:ENC(...)}
      bucket: ims
      create-bucket: false
      base-path: <theo service>
```

### `path-style` không cần khai

`FileStorageProvider.CEPH` mang mặc định `pathStyleByDefault = true`. RGW chỉ hiểu virtual-host
style (`http://<bucket>.host/key`) khi cụm có wildcard DNS **và** đã đặt `rgw_dns_name`; lab và
phần lớn cài đặt nội bộ không có, nên mặc định `false` là mọi request fail.

Khai `path-style: false` tường minh trong cấu hình sẽ **thắng** mặc định của provider — đó là lý do
trường này là `Boolean` (nullable) chứ không phải `boolean`: cần phân biệt "chưa khai" với "khai
tường minh false".

### `create-bucket: false` là CỐ Ý — đừng đổi

`CephFileStorage` (và `S3FileStorage`) **gọi mạng ngay trong constructor** khi `createBucket=true` (`ensureBucket()` →
`headBucket`). Bean dựng lúc khởi động, nên một storage trỏ endpoint không tới được sẽ làm **cả
service không boot** — dù storage đó không phải `default-storage` và chưa ai dùng tới.

`CephBootSafetyTest` khoá cả hai chiều và chạy trong mọi lần `gradlew test` (không cần mạng). Nếu
bạn định đổi sang `true`, đọc test đó trước.

## Lab Ceph RGW — 10.15.24.200

| | |
|---|---|
| Endpoint S3 | `http://10.15.24.200:7480` |
| Container | `ceph-lab` (`quay.io/ceph/demo:latest-squid`), `--net=host`, `--memory 4g` |
| Dữ liệu | `/home/ceph-lab/{etc,lib,log}` — **cố ý không nằm trên `/`** |
| Credential | `/home/ceph-lab/rgw.env` (chmod 600, không commit) |
| User RGW | `dtnn`, bucket `ims` |
| Daemon | `DEMO_DAEMONS=osd,rgw` — bỏ mds/nfs/rbd_mirror/rest_api/crash cho nhẹ |
| Thực dùng | ~650 MiB RAM, 100 GiB pool |

```bash
docker logs --tail 50 ceph-lab          # log khởi động
docker exec ceph-lab ceph -s            # sức khoẻ cụm
docker exec ceph-lab radosgw-admin user info --uid=dtnn
docker restart ceph-lab                 # khởi động lại
docker rm -f ceph-lab                   # gỡ (dữ liệu vẫn ở /home/ceph-lab)
```

### Giới hạn phải biết khi đọc kết quả từ lab này

- **1 OSD, file-backed.** `ceph -s` luôn `HEALTH_WARN` vì `OSD count 1 < osd_pool_default_size 2`.
  Đây là trạng thái bình thường của lab, không phải sự cố.
- **Hiệu năng và hành vi lỗi KHÔNG đại diện production.** Không có replication thật, không mô phỏng
  được mất node hay recovery. Chỉ dùng lab này để kiểm **tương thích API**.
- **Bản Squid (v19), image cập nhật lần cuối 12/2024.** Image chính thức `quay.io/ceph/ceph` có
  v20.x nhưng không phải all-in-one. Khi biết bản Ceph của prod, đối chiếu lại và cân nhắc dựng
  theo bản đó.
- Máy `.200` đang chạy 16 container khác + `gitlab-runner`, và `/` chỉ còn ~5G. **Kiểm `df -h /`
  trước khi pull thêm image nào lên máy này.**

## Bộ test tương thích

`src/test/java/com/fis/file/compat/` — tự bỏ qua khi thiếu `COMPAT_ENDPOINT`, nên `gradlew build`
không cần MinIO/Ceph nào đang chạy.

Chạy **3 cấu hình** để tách bug code khỏi khác biệt của Ceph:

```bash
# 1. tham chiếu — MinIO qua MinIO SDK (đường production đang chạy)
./gradlew :library:fis-file:test --tests "com.fis.file.compat.*" \
  -PCOMPAT_PROVIDER=minio -PCOMPAT_ENDPOINT=http://10.15.24.72:9000 \
  -PCOMPAT_ACCESS_KEY=dtnnminio -PCOMPAT_SECRET_KEY=... -PCOMPAT_BUCKET=ims

# 2. CÙNG MinIO nhưng qua AWS SDK — lỗi ở đây là bug S3FileStorage, KHÔNG phải Ceph
./gradlew :library:fis-file:test --tests "com.fis.file.compat.*" \
  -PCOMPAT_PROVIDER=s3 -PCOMPAT_ENDPOINT=http://10.15.24.72:9000 \
  -PCOMPAT_ACCESS_KEY=dtnnminio -PCOMPAT_SECRET_KEY=... -PCOMPAT_BUCKET=ims \
  -PCOMPAT_PATH_STYLE=true

# 3. Ceph RGW — phần còn lại mới là khác biệt của Ceph
./gradlew :library:fis-file:test --tests "com.fis.file.compat.*" \
  -PCOMPAT_PROVIDER=ceph -PCOMPAT_ENDPOINT=http://10.15.24.200:7480 \
  -PCOMPAT_ACCESS_KEY=... -PCOMPAT_SECRET_KEY=... -PCOMPAT_BUCKET=ims
```

Truyền qua `-P` chứ không phải biến môi trường: Gradle không tự chuyển env của shell vào JVM test,
và với daemon đang sống thì env còn có thể là của lần khởi động trước. `build.gradle.kts` nhận `-P`
rồi đặt lại thành env cho JVM test.

**Kiểm `skipped="0"` trong `build/test-results/test/*.xml`.** Nếu cấu hình không tới được JVM test
thì toàn bộ bị skip mà Gradle vẫn báo `BUILD SUCCESSFUL` — xanh giả.

Kết quả 2026-08-22: **14/14 pass, 0 skipped** trên cả 3 cấu hình (11 ca compat + 3 ca
`CephBootSafetyTest`).

## Còn treo với bên vận hành Ceph prod

Lab chỉ chống lệch pha ở **tầng API**. Chưa có các giá trị dưới đây thì tầng cấu hình vẫn có thể lệch:

- Bản Ceph của prod
- Path-style hay virtual-host (có đặt `rgw_dns_name` không)
- Tên zonegroup dùng khi ký SigV4 — lab dùng `us-east-1` có thể pass mà prod fail
- TLS: chứng thư nội bộ hay public CA (chứng thư nội bộ phải nạp truststore vào container)
- Credential tĩnh hay STS/assume-role (`CephFileStorage` có `sessionToken` nhưng luồng STS khác)
- Có bật versioning / object lock / lifecycle không — code dùng `versionId`
- Giới hạn hạn dùng presigned URL (mặc định code là 15 phút)
