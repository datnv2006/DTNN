/**
 * Endpoint của app LOG.
 *
 * File RIÊNG của project này — **cố ý KHÔNG khai vào `src/app/core/api.const.ts`** (file do đối tác
 * gửi và ghi đè mỗi lần cập nhật base). Đối tác đổi `api.const.ts` thì file này không ảnh hưởng.
 *
 * ⚠️ Thêm một context path mới ở đây thì PHẢI thêm vào cả 2 chỗ, không thì lời gọi API rơi vào
 * SPA fallback và nhận `index.html` với **HTTP 200** (không phải 404 — nên rất khó lần ra):
 *   1. `projects/log/proxy.log.json`  (dev, prefix phải kết thúc bằng `/`)
 *   2. `projects/log/nginx.conf`      (prod, regex phải chứa `/api/`)
 */

/**
 * log-service, vào qua predicate `Path=/log/**` + `StripPrefix=1` của api-gateway
 * (xem backend/api-gateway/src/main/resources/gateway-routes.yml).
 *
 * Service tự khai `server.servlet.context-path=/api` nên đường cuối là `/log/api/...`.
 */
const logServiceContextPath = '/log/api';

/** notify-service — hộp thư cá nhân (kênh WEB) qua api-gateway. */
const notifyServiceContextPath = '/notify/api';

/** Mã app WEB của web này trong NTF_CLIENT_APP (notify-service) — hộp thư chỉ hiện phân hệ của app. */
export const NOTIFY_WEB_APP_CODE = 'DTNN_LOG_WEB';

export const apiLog = {
  /**
   * Hộp thư thông báo cá nhân (kênh WEB) — bắt buộc `appCode` (15/10/2026). `HttpApiService` không tự nối
   * query string nên ghép thẳng vào URL.
   */
  notification: {
    inboxSearch: `${notifyServiceContextPath}/inbox/search?appCode=${NOTIFY_WEB_APP_CODE}`,
    unreadCount: `${notifyServiceContextPath}/inbox/unread-count?appCode=${NOTIFY_WEB_APP_CODE}`,
    markRead: `${notifyServiceContextPath}/inbox/{id}/read`,
  },
  /**
   * Lịch sử thay đổi dữ liệu (màn S11). Nguồn: MongoDB `table_log` + `column_log`, do
   * `AuditEventKafkaListener` của `library/fis-audit` ghi từ topic `dtnn.audit.entity-change`.
   */
  auditLog: {
    search: `${logServiceContextPath}/audit-log/search`,
    /** Chi tiết = diff từng cột (oldValue -> newValue). `{id}` là `table_log._id`. */
    detail: `${logServiceContextPath}/audit-log/{id}/detail`,
  },

  /**
   * Danh mục ứng dụng ghi vết thay đổi dữ liệu (bảng `AUDIT_CLIENT_APP` của log-service).
   * `list` trả TOÀN BỘ app (kể cả ngừng dùng) cho dropdown/tra cứu tên. `delete` là xoá mềm (`STATUS=0`).
   */
  auditClientApp: {
    search: `${logServiceContextPath}/audit-client-app/search`,
    list: `${logServiceContextPath}/audit-client-app/list`,
    detail: `${logServiceContextPath}/audit-client-app/{id}`,
    create: `${logServiceContextPath}/audit-client-app/create`,
    update: `${logServiceContextPath}/audit-client-app/update/{id}`,
    delete: `${logServiceContextPath}/audit-client-app/delete/{id}`,
  },

  /**
   * Log lượt gọi HTTP. Nguồn: MongoDB `http_exchange_log`, do `HttpLogKafkaListener` của
   * `library/fis-logging-processor` ghi từ topic `dtnn.log.http-exchange`.
   *
   * Gồm CẢ 2 chiều: `origin=SERVER` (request vào service) và `origin=CLIENT` (service gọi ra
   * bên thứ 3). Nối 2 chiều của cùng một request bằng `requestId`.
   */
  httpLog: {
    search: `${logServiceContextPath}/http-exchange-log/search`,
    /** Chi tiết mới có headers + body. Màn danh sách cố ý KHÔNG trả body (nặng + nhạy cảm). */
    detail: `${logServiceContextPath}/http-exchange-log/{id}`,
  },
} as const;
