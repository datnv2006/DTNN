/**
 * Endpoint của log-service, gọi từ app DTNN (màn "Bật/tắt audit theo bảng" —
 * `features/audit-config`, chuyển từ app `log` sang đây 2026-09-09 theo yêu cầu gộp menu).
 *
 * File RIÊNG của project này, tách khỏi `api.dtnn.const.ts` (đối tác gửi, ghi đè mỗi lần cập nhật
 * base) theo đúng convention đã có ở `projects/log/src/app/core/api.log.const.ts`.
 *
 * ⚠️ Thêm một context path mới ở đây thì PHẢI thêm vào cả 2 chỗ, không thì lời gọi API rơi vào
 * SPA fallback và nhận `index.html` với **HTTP 200** (không phải 404 — nên rất khó lần ra):
 *   1. `projects/dtnn/proxy.dtnn.json`  (dev, prefix phải kết thúc bằng `/`)
 *   2. `projects/dtnn/nginx.conf`       (prod, regex phải chứa `/api/`)
 */

/**
 * category-service, vào qua predicate `Path=/category/**` + `StripPrefix=1` của api-gateway
 * (xem backend/api-gateway/src/main/resources/gateway-routes.yml).
 * Service tự khai `server.servlet.context-path=/api` nên đường cuối là `/category/api/...`.
 *
 * ⚠️ 2026-09-09: Chuyển từ log-service sang category-service theo yêu cầu PM.
 * Nếu sau này chạy lại log-service + muốn dùng audit-config ở đó, đổi lại thành `/log/api`.
 */
const logServiceContextPath = '/category/api';

export const apiLog = {
  /**
   * Bật/tắt audit theo entity. Bảng Oracle `AUDIT_CONFIG` + cache Redis.
   *
   * ⚠️ `audit.enabled=true` trong `backend.yml` CHƯA ĐỦ để có log — entity phải có dòng
   * `ENABLED='Y'` ở đây. Đây là lý do màn này tồn tại.
   */
  auditConfig: {
    search: `${logServiceContextPath}/audit-config/search`,
    save: `${logServiceContextPath}/audit-config/save`,
    update: `${logServiceContextPath}/audit-config/update/{id}`,
    delete: `${logServiceContextPath}/audit-config/delete/{id}`,
    /** Danh sách bảng có thể bật audit (đọc metadata DB). */
    tables: `${logServiceContextPath}/audit-config/tables`,
    /** Bật/tắt nhanh 1 dòng. */
    toggle: `${logServiceContextPath}/audit-config/toggle/{id}`,
    /** Nạp lại cache Redis — sửa cấu hình mà không gọi cái này thì phải chờ TTL (tới 1 giờ). */
    refreshCache: `${logServiceContextPath}/audit-config/refresh-cache`,
    /** Bật/tắt nhiều bản ghi cùng lúc (batch) - gửi { ids: number[], enabled: boolean }. */
    bulkUpdate: `${logServiceContextPath}/audit-config/bulk-update`,
  },
} as const;
