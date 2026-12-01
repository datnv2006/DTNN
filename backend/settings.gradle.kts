rootProject.name = "backend"

include("library:deps-bom")
include("library:fis-cache")
include("library:fis-core")
include("library:fis-common")
include("library:fis-data")
include("library:fis-file")
include("library:fis-logging")
include("library:fis-logging-processor")
include("library:fis-messaging")
include("library:fis-notification")
include("library:fis-security")
include("library:fis-data-permission")
include("library:fis-integration")
include("library:fis-audit")
// Feed sang Kho dữ liệu dùng chung (02/11/2026): Hibernate listener + điểm đẩy tường minh -> Kafka.
// Xem plans/261102-1416-feed-kafka-kho-du-lieu-dung-chung/.
include("library:fis-feed")
include("api-gateway")
// Tách từ business-service theo domain (2026-08-04) — mỗi service tự sở hữu entity/repository,
// kể cả các bảng danh mục dùng chung (WAREHOUSE, GOODS, DOC_TYPE, AP_DOMAIN) và hạ tầng
// (DOCUMENT*, DOC_LINE, DATA_PERMISSION*). Cùng schema dtnn_business.
include("category-service")
// config-engine-service (2026-09-29) — DOI TEN tu inout-service; inout-service (2026-09-22) GOP
// import-service + export-service. Ly do gop: mo hinh chung tu dong bo 31 bang chung tu, 2 service
// ghi CUNG bang chi khac DIRECTION va trung 84/137 file y het nhau.
// Khong dat lai ten business-service (ten da go 2026-08-04, pham vi khac: khong co danh muc/QLCL).
include("config-engine-service")
// inventory-service (2026-09-29) — DOI TEN tu control-quality (ban inventory-service rong 2026-09-24
// da xoa). Luu kho: The kho + The kiem ke (chuyen tu inout-service), So theo doi bao quan, Bao hanh
// bao duong, Chi tieu chat luong/kho. Cung schema dtnn_business.
include("inventory-service")
include("file-convert-service")
include("common")
// Phan he BAO CAO DONG (Jasper) — gop tu repo report-tool/report-backend 2026-08-22.
// Cung schema dtnn_business; 10 bang REPORT_* khai trong Document/database/_gen_ddl.py.
include("report-service")
// BPM engine (Flowable 7.2) — schema RIÊNG dtnn_bpm (chốt 2026-08-21), không đụng
// dtnn_business; engine tự tạo 45 bảng ACT_*/FLW_* trong đó, không khai ở _gen_ddl.py.
// Đưa vào lại 2026-08-21 sau khi chốt chuyển luồng nhập/xuất sang cấu hình bằng Flowable;
// bản gỡ 2026-08-12 là bản Camunda 7.24, khác hẳn. Xem plans/260821-1020-flowable-*/.
include("bpm-service")
include("bpm-client")
// Luồng ký duyệt dùng chung (báo cáo + chứng từ nhập/xuất) — opt-in qua @Import(ApprovalScanConfig).
// Xem plans/261008-1922-gop-luong-ky-duyet-fis-approval/.
include("library:fis-approval")
// Log service (2026-09-07) — GÁNH vai trò consumer Kafka->Mongo + API tra log ra khỏi
// category-service. 4 cờ `audit.consumer|api.enabled` và `logging.processor.kafka.consumer|api
// .enabled` chuyển sang đây và PHẢI là false bên category-service: bật cả hai nơi thì Kafka chia
// partition giữa 2 writer, mỗi bên ghi một phần mà không báo lỗi. Không có bảng Oracle riêng
// (chỉ đọc AUDIT_CONFIG của fis-audit). Xem plans/260907-1545-notify-log-service/.
include("log-service")
// Notify service (2026-09-07) — CONSUMER CÒN THIẾU của RabbitMQ queue `outbound-notify-event`.
// Producer đã có từ trước ở mọi service (POST /notification/send) nhưng chưa ai đọc queue.
// Cấu hình template + provider ở Oracle (NTF_TEMPLATE/NTF_PROVIDER, khai trong
// Document/database/_gen_ddl.py); log gửi + device token + hộp thư ở MongoDB.
include("notify-service")
include("jobrunr-service")
// Gateway SMS GIA (14/10/2026) — chi DEV: nhan tin nhu nha cung cap SMS, ghi ra file JSONL, khong gui that.
// Doc lap voi library/common. Xem fake-sms-gateway/README.md.
include("fake-sms-gateway")

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("libs.versions.toml"))
        }
    }
}
