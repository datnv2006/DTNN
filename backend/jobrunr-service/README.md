# jobrunr-service

Service quản lý và giám sát tiến trình, port `8099`, context path `/api`.
Gateway chuyển `/jobrunr/api/**` thành `/api/**` qua `StripPrefix=1`.

## Chuẩn bị Oracle

Chạy [001_thread_tables.sql](src/main/resources/sql/001_thread_tables.sql) **một lần** trên schema DTNN mà service dùng. Script chỉ tạo bảng `thread_app`, `thread_group`, `thread_management`, `shedlock`; không xóa dữ liệu. Cần tài khoản Oracle có quyền tạo bảng. JobRunr tự tạo các bảng và view `jobrunr_*` khi khởi động (`skip-create: false`). Chỉ chạy [002_jobrunr_jobs_stats.sql](src/main/resources/sql/002_jobrunr_jobs_stats.sql) để sửa chữa khi view thống kê bị ghi đè hoặc thiếu cột; script này phải luôn đồng bộ với phiên bản JobRunr đang dùng. [sample_thread.sql](src/main/resources/sql/sample_thread.sql) chỉ dùng ở môi trường phát triển.

## Backup theo lịch lên Ceph

Service có hai thread backup, được cấu hình như các thread JobRunr khác trong `thread_management`:

- `com.fis.jobrunr.thread.TableDataBackupThread`: `params` JSON, ví dụ
  `{"schema":"DTNN_BUSINESS","tables":["AP_DOMAIN","WAREHOUSE"]}`.
- `com.fis.jobrunr.thread.PackageBackupThread`: `params` JSON, ví dụ
  `{"schema":"DTNN_BUSINESS","packages":["PKG_EXAMPLE"]}`.

Mỗi thread có lịch độc lập (`schedule_type`/`schedule_value`). Thread dữ liệu xuất các bảng thành
các lệnh `INSERT` trong một file SQL; thread package lấy DDL package và body (nếu có). Cả hai đặt
tên file theo thời điểm export, upload vào bucket/prefix Ceph cấu hình (`backup/database/` hoặc
`backup/packages/`) và chỉ kết thúc thành công sau khi upload trả về object key.

Cấu hình Ceph qua `CEPH_RGW_ENDPOINT`, `CEPH_RGW_REGION`, `CEPH_RGW_ACCESS_KEY`,
`CEPH_RGW_SECRET_KEY` và `CEPH_RGW_BUCKET`. Tạo sẵn bucket ở Ceph; service không tự tạo bucket.
Khi upload thành công, file tạm bị xóa. Nếu export hoặc upload thất bại, file tạm được giữ dưới
`BACKUP_ROOT` để hỗ trợ kiểm tra.

## Đồng bộ dữ liệu từ API vào bảng `SYNC_*`

`com.fis.jobrunr.thread.ApiTableSyncThread` gọi API qua `ITG_ENDPOINT` (endpoint `ACTIVE=1`,
`ENDPOINT_TYPE='EXTERNAL_SYNC'`; token/mật khẩu ở `AUTH_TYPE` + `CREDENTIAL_ENC`, không để trong `params`).
`RESPONSE_EXTRACT` của endpoint phải có khoá chứa mảng bản ghi, vd `{"items":"$.data.items"}`.
Mỗi bảng khai ở `params.tables[]`: `table`, `endpoint`, `input`, `itemsField` (mặc định `items`), `paging`
(`size`, `startPage`, `maxPages`, `totalField`; endpoint dùng `${input.page}`, `${input.size}`), `fieldMap`
(trường API → cột DB), `autoMap` (khớp theo tên, **bỏ qua cột `*_ID`**), `keyColumns` (MERGE), `lookups`
(mã → ID bảng nội bộ), `softDelete`, `idColumn`/`sequence`, `replaceBy`/`replaceAll`/`regenerateId`, `enabled`.

- **Phân trang** dừng khi trang trả 0 bản ghi hoặc đủ `totalField` — không dừng vì "trang ngắn" (API có thể tự hạ
  `size`). Hết `maxPages` mà chưa dừng thì lỗi.
- **Quy tắc ID:** bảng nào có bảng khác trỏ vào ID của nó thì dùng ID NGUỒN làm khoá chính (`fieldMap id → cột PK`,
  `keyColumns` = cột PK), KHÔNG dùng `replaceBy`/`replaceAll` + sequence (ID đổi số mỗi lần chạy → mất liên kết;
  tiến trình từ chối nếu thiếu `regenerateId: true`). `replaceBy` chỉ xoá con của cha có mặt trong dữ liệu lần này;
  `replaceAll` xoá cả bảng (nguồn là snapshot đầy đủ). Có bản ghi bị bỏ qua thì replace từ chối chạy.
- **`softDelete`** (`STATUS=0` cho dòng không còn ở nguồn, bật lại khi xuất hiện lại) không chạy khi API trả rỗng
  hoặc có bản ghi bị bỏ qua. Mốc thời gian cắt về giây vì `SYNCED_AT` là kiểu DATE.
- Mỗi bảng chạy trong 1 transaction; một dòng lỗi thì cả bảng rollback và log khoá dòng đó. Trường vắng trong
  bản ghi API thì giữ giá trị cũ; trường `null` tường minh thì ghi NULL. Khoá lạ trong `params` bị báo lỗi.
- Ví dụ đầy đủ: Javadoc đầu class. Seed chạy thử trên DEV: [api_table_sync_sample.sql](src/main/resources/sql/api_table_sync_sample.sql).

## Cấu hình và chạy

Đặt `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` cho schema Oracle DTNN; `DB_PASSWORD` không có giá trị mặc định. Có thể đặt `KEYCLOAK_ISSUER_URI`, `JOBRUNR_WORKER_COUNT` và `JOBRUNR_PORT` khi cần. Service dùng ShedLock JDBC trên bảng `shedlock` và yêu cầu Bearer token cho API nghiệp vụ. Dashboard JobRunr riêng được tắt; màn giám sát Angular dùng `/api/monitor/**`.

Từ thư mục `backend`:

```powershell
.\gradlew.bat :jobrunr-service:build
.\gradlew.bat :jobrunr-service:bootRun
```

Sau khi có DB và Keycloak, kiểm tra `http://localhost:8099/api/actuator/health`, Swagger tại `http://localhost:8099/api/swagger-ui.html`, rồi thử qua gateway: `GET /jobrunr/api/monitor/dashboard` và `GET /jobrunr/api/thread-management/get-by-group-id` với Bearer token.
