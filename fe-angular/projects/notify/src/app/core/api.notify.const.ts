/**
 * Endpoint của app NOTIFY.
 *
 * File RIÊNG của project này — **cố ý KHÔNG khai vào `src/app/core/api.const.ts`** (file do đối tác
 * gửi và ghi đè mỗi lần cập nhật base). Đối tác đổi `api.const.ts` thì file này không ảnh hưởng.
 *
 * ⚠️ Thêm một context path mới ở đây thì PHẢI thêm vào cả 2 chỗ, không thì lời gọi API rơi vào
 * SPA fallback và nhận `index.html` với **HTTP 200** (không phải 404 — nên rất khó lần ra):
 *   1. `projects/notify/proxy.notify.json`  (dev, prefix phải kết thúc bằng `/`)
 *   2. `projects/notify/nginx.conf`         (prod, regex phải chứa `/api/`)
 */

/**
 * notify-service, vào qua predicate `Path=/notify/**` + `StripPrefix=1` của api-gateway
 * (xem backend/api-gateway/src/main/resources/gateway-routes.yml).
 *
 * Service tự khai `server.servlet.context-path=/api` nên đường cuối là `/notify/api/...`.
 */
const notifyServiceContextPath = '/notify/api';

/** Mã app WEB của web này trong NTF_CLIENT_APP (notify-service) — hộp thư chỉ hiện phân hệ của app. */
export const NOTIFY_WEB_APP_CODE = 'DTNN_NOTIFY_WEB';

export const apiNotify = {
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
   * Cấu hình template thông báo. Nguồn: Oracle `NTF_TEMPLATE` — **bảng Oracle duy nhất** của
   * notify-service (log gửi / hộp thư / device token nằm ở MongoDB).
   *
   * Khoá nghiệp vụ là **4 trục**: đơn vị × phân hệ × kênh × sự kiện
   * (`UK_NTF_TEMPLATE_1` unique trên đúng bộ đó).
   */
  template: {
    search: `${notifyServiceContextPath}/notify-template/search`,
    detail: `${notifyServiceContextPath}/notify-template/{id}`,
    create: `${notifyServiceContextPath}/notify-template/create`,
    update: `${notifyServiceContextPath}/notify-template/update/{id}`,
    /** Soft delete: backend đặt `STATUS=0`, dòng vẫn hiện trong danh sách với badge trạng thái. */
    delete: `${notifyServiceContextPath}/notify-template/delete/{id}`,
    /**
     * Xem trước nội dung render. Nhận `titleTemplate`/`bodyTemplate` đang soạn (chưa lưu) HOẶC
     * `templateId` của bản đã lưu.
     *
     * ⚠️ Sai cú pháp FreeMarker **không** trả lỗi HTTP — lỗi nằm ở field `error` của response.
     * Người dùng đang gõ dở là chuyện thường, không được để đỏ toàn trang.
     */
    preview: `${notifyServiceContextPath}/notify-template/preview`,
    /** Tra template hiệu lực theo 4 khoá — engine gửi dùng nội bộ, mở ra để đối soát cấu hình. */
    resolve: `${notifyServiceContextPath}/notify-template/resolve`,
  },

  /**
   * Danh mục ứng dụng nhận thông báo (`NTF_CLIENT_APP`). Mỗi app WEB/MOBILE khai: kênh, địa chỉ gốc
   * (ghép với đường dẫn tương đối của template), phân hệ phục vụ và — với MOBILE — khoá Firebase.
   *
   * ⚠️ Khoá Firebase là WRITE-ONLY: `credentialJson` chỉ gửi lên, response chỉ có `fcmProjectId`
   * và `hasCredential`.
   */
  clientApp: {
    search: `${notifyServiceContextPath}/notify-client-app/search`,
    detail: `${notifyServiceContextPath}/notify-client-app/{id}`,
    create: `${notifyServiceContextPath}/notify-client-app/create`,
    update: `${notifyServiceContextPath}/notify-client-app/update/{id}`,
    /** Soft delete: backend đặt `STATUS=0`. */
    delete: `${notifyServiceContextPath}/notify-client-app/delete/{id}`,
  },

  /**
   * Log gửi thông báo — nguồn: MongoDB `notify_send_log`.
   *
   * Độ hạt một dòng là **(sự kiện × kênh × người nhận)**, không phải một dòng cho cả sự kiện:
   * một lần gửi cho 3 người trên 2 kênh sinh 6 dòng. Gộp lại thì khi 1/3 email bị lỗi sẽ không
   * biết là ai — mà "gửi được cho ai" là câu hỏi đầu tiên khi có khiếu nại.
   *
   * ⚠️ **Màn QUẢN TRỊ.** Trả log gửi của MỌI người kèm nội dung đã render (họ tên, số hồ sơ,
   * số điện thoại). Route này phải được siết ở gateway, chỉ mở cho nhóm quản trị. Hộp thư của
   * từng người là `inbox` bên dưới — endpoint khác, luôn lọc theo người đang đăng nhập.
   */
  sendLog: {
    search: `${notifyServiceContextPath}/notify-send-log/search`,
    /** Gửi lại tay một lượt FAILED (EMAIL/SMS/MOBILE) — cùng cơ chế với job gửi lại tự động. */
    resend: (id: string): string => `${notifyServiceContextPath}/notify-send-log/${encodeURIComponent(id)}/resend`,
  },

  /**
   * Hộp thư thông báo trong ứng dụng (kênh WEB).
   *
   * Backend LUÔN lọc theo người đang đăng nhập — `recipient`/`channelCode` gửi lên bị bỏ.
   *
   * `stream` là SSE và **không nhận header `Authorization`** (`EventSource` của trình duyệt
   * không gắn được). Luồng đúng: gọi `streamTicket` (có Bearer) lấy vé, rồi mở
   * `stream?ticket=...`. Vé sống 30 giây và **dùng một lần** — nối lại sau khi đứt phải lấy vé
   * mới. Mở `stream` không kèm vé hợp lệ sẽ nhận 401.
   */
  inbox: {
    search: `${notifyServiceContextPath}/inbox/search`,
    unreadCount: `${notifyServiceContextPath}/inbox/unread-count`,
    markRead: `${notifyServiceContextPath}/inbox/{id}/read`,
    streamTicket: `${notifyServiceContextPath}/inbox/stream-ticket`,
    stream: `${notifyServiceContextPath}/inbox/stream`,
  },

  /**
   * 4 danh mục mã mà màn cấu hình template cần đổ dropdown. Dùng `AP_DOMAIN` của
   * **category-service** (CRUD `ap-domain` chỉ mở ở đó), không phải của notify-service.
   *
   * | TYPE | Dùng cho |
   * |---|---|
   * | `NOTIFY_ORG_UNIT` | đơn vị tổ chức — FPT · VIETTEL · EVN · DEFAULT |
   * | `NOTIFY_MODULE` | phân hệ — IMPORT · EXPORT · QUALITY · REPORT · CATEGORY · SYSTEM |
   * | `NOTIFY_CHANNEL` | kênh gửi — EMAIL · SMS · WEB · MOBILE |
   * | `NOTIFY_SMS_ENDPOINT` | `ITG_ENDPOINT.CODE` nào là gateway SMS (bảng đó không có khái niệm "kênh") |
   *
   * ⚠️ Context path là `/category/api`, KHÁC `/notify/api` — nên `proxy.notify.json` và
   * `nginx.conf` phải khai **cả hai** prefix.
   */
  apDomain: {
    // `HttpApiService.handleParseUrl` chỉ THAY placeholder `{key}` trong URL, không tự nối query
    // string. Thiếu `?type={type}` là backend nhận request không có `type` → 400
    // MissingServletRequestParameterException (lỗi đỏ ngay khi mở màn template, 28/09).
    byTypeActive: '/category/api/ap-domain/by-type-active?type={type}',
  },
} as const;

/**
 * Trạng thái một lượt gửi — khớp `com.fis.notify.model.enums.NotifySendStatus` của backend.
 *
 * Backend lưu CHUỖI (không phải ordinal) nên thêm/bớt trạng thái không làm lệch dữ liệu đã ghi.
 * Nhưng FE và BE lệch danh sách này thì màn tra cứu hiện mã trạng thái thô mà không có lỗi nào —
 * thêm trạng thái ở backend phải thêm cả ở đây VÀ ở `vi.json`/`en.json`.
 *
 * 4 trạng thái KHÔNG-GỬI là phần quan trọng nhất: bên phát sự kiện tin là thông báo đã đi, và
 * đây là chỗ duy nhất phản bác được điều đó.
 */
export const NOTIFY_SEND_STATUS = {
  /** Đã đưa cho bên gửi và bên gửi nhận. Với SMS: gateway trả OK — KHÔNG bảo đảm máy nhận. */
  SENT: 'SENT',
  /** Bên gửi trả lỗi hoặc ném exception. `errorMessage` có lý do. */
  FAILED: 'FAILED',
  /** Lỗi tạm thời, đang chờ gửi lại tự động ở `nextRetryAt` (NTF_TEMPLATE.RETRY_NUMBER / RETRY_INTERVAL_SEC). */
  RETRYING: 'RETRYING',
  /** Chưa cấu hình template cho (đơn vị × phân hệ × kênh × sự kiện). Không phải lỗi hệ thống. */
  NO_TEMPLATE: 'NO_TEMPLATE',
  /** Template vỡ khi render (thiếu thẻ đóng, thiếu biến, bị chặn bảo mật). CỐ Ý không gửi. */
  RENDER_ERROR: 'RENDER_ERROR',
  /** Có template, render xong, nhưng không có địa chỉ dùng được cho kênh đó. */
  NO_ADDRESS: 'NO_ADDRESS',
  /** Kênh chưa dựng được trên môi trường hiện tại (MOBILE: chưa có credential FCM). */
  UNSUPPORTED_CHANNEL: 'UNSUPPORTED_CHANNEL',
} as const;

/** `AP_DOMAIN.TYPE` mà app này đọc. Gõ sai là dropdown rỗng mà không có lỗi nào. */
export const NOTIFY_AP_DOMAIN_TYPE = {
  ORG_UNIT: 'NOTIFY_ORG_UNIT',
  MODULE: 'NOTIFY_MODULE',
  CHANNEL: 'NOTIFY_CHANNEL',
  SMS_ENDPOINT: 'NOTIFY_SMS_ENDPOINT',
} as const;
