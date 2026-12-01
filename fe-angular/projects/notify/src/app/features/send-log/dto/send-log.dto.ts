/**
 * Một lượt gửi thông báo tới MỘT người nhận trên MỘT kênh — MongoDB `notify_send_log`.
 *
 * Khớp `com.fis.notify.document.NotifySendLog`. Độ hạt là **(sự kiện × kênh × người nhận)**: một
 * lần gửi cho 3 người trên 2 kênh sinh 6 dòng.
 *
 * ⚠️ Chứa nội dung đã render (`renderedBody`) và có thể chứa `providerResponse` thô của gateway
 * SMS — dữ liệu cá nhân. Màn dùng nó là màn quản trị.
 */
export interface NotifySendLog {
  /** `_id` của Mongo — chuỗi, KHÔNG phải số (khác id của các bảng Oracle trong hệ này). */
  id: string;

  // --- Khoá nghiệp vụ -----------------------------------------------------------------------
  eventCode?: string | null;
  orgUnitCode?: string | null;
  moduleCode?: string | null;
  /** EMAIL / SMS / WEB / MOBILE. `null` khi chưa xác định được kênh nào. */
  channelCode?: string | null;
  /** Id template đã dùng. `null` khi `status = NO_TEMPLATE`. */
  templateId?: number | null;
  /** Đường gửi cụ thể — mã `ITG_ENDPOINT` với SMS, `null` với kênh chỉ có một đường. */
  senderCode?: string | null;

  // --- Người nhận ---------------------------------------------------------------------------
  recipient?: string | null;
  /** USERNAME / USERCODE / PHONE / EMAIL — cách hiểu `recipient`. */
  recipientType?: string | null;

  // --- Nội dung đã render -------------------------------------------------------------------
  renderedTitle?: string | null;
  renderedBody?: string | null;
  /** HTML hoặc TEXT — loại nội dung của `renderedBody` TẠI LÚC GỬI (template có thể đã bị sửa). */
  contentType?: string | null;
  /** Biến đã dùng để render — cần khi phải dựng lại đúng nội dung đã gửi. */
  variables?: Record<string, unknown> | null;

  // --- Kết quả ------------------------------------------------------------------------------
  /** Xem `NOTIFY_SEND_STATUS`. */
  status?: string | null;
  /** Lý do đọc được khi `status` khác `SENT`. Với `RENDER_ERROR` là nguyên văn lỗi FreeMarker. */
  errorMessage?: string | null;
  /** Response thô của bên thứ 3 (SMS gateway) để đối soát. */
  providerResponse?: string | null;
  /** Số lượt notify đã gửi cho dòng này (lần đầu + gửi lại). Dòng cũ trước 14/10/2026 có thể `null`. */
  attemptCount?: number | null;
  /** Số lượt tối đa = 1 + RETRY_NUMBER của template lúc gửi; bấm Gửi lại cộng thêm 1. */
  maxAttempts?: number | null;
  /** Khoảng giữa 2 lượt gửi lại tự động (giây). */
  retryIntervalSec?: number | null;
  /** ISO-8601. Mốc gửi lại kế tiếp khi `status = RETRYING`. */
  nextRetryAt?: string | null;
  /** ISO-8601. Mốc lượt gửi gần nhất. */
  lastAttemptAt?: string | null;
  /** Người bấm Gửi lại cho lượt gần nhất; `null` = tự động. */
  lastAttemptBy?: string | null;
  /** Các lượt TRƯỚC lượt hiện tại, cũ trước. */
  attemptHistory?: SendLogAttempt[] | null;

  // --- Truy vết -----------------------------------------------------------------------------
  /**
   * Nối sang `http_exchange_log.requestId` của log-service.
   *
   * ⚠️ Chỉ join được khi `ITG_ENDPOINT.HEADER_TEMPLATE` của gateway có khai
   * `"X-Request-Id": "${input.requestId}"` — không có gì tự gắn header đó.
   */
  requestId?: string | null;
  /** `NotifyRequest.correlationId` do bên phát sự kiện truyền — nối về nghiệp vụ gốc. */
  correlationId?: string | null;
  /** ISO-8601. Mốc TTL (giữ 90 ngày) và cột sắp mặc định. */
  createdAt?: string | null;
  /** Mốc người nhận đã đọc — CHỈ kênh WEB. `null` = chưa đọc. */
  readAt?: string | null;
}

/** Một lượt gửi đã qua của cùng dòng log. */
export interface SendLogAttempt {
  at?: string | null;
  status?: string | null;
  errorMessage?: string | null;
  /** Người bấm Gửi lại; `null` = tự động. */
  by?: string | null;
}

/** Hình dạng `PageableResponse` của backend — khai lại tại chỗ như `TemplatePageResponse`. */
export interface SendLogPageResponse {
  content: NotifySendLog[];
  pageNumber: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
  numberOfElements: number;
}

/** Điều kiện lọc gửi lên backend. Mọi trường TUỲ CHỌN — undefined = không lọc theo trường đó. */
export interface SendLogSearchCriteria {
  eventCode?: string;
  orgUnitCode?: string;
  moduleCode?: string;
  channelCode?: string;
  /** Khớp CHÍNH XÁC — người vận hành dán địa chỉ/số/username từ khiếu nại vào. */
  recipient?: string;
  status?: string;
  /**
   * `true` = chỉ lấy lượt KHÔNG thành công (mọi trạng thái khác `SENT`).
   *
   * Tách khỏi `status` có chủ đích: câu hỏi thường gặp là "có gì không gửi được không", trả lời
   * bằng `status` thì phải chọn lần lượt 5 trạng thái lỗi.
   *
   * ⚠️ `false` phải gửi thành `undefined`, không gửi `false` lên: backend coi non-null là CÓ lọc,
   * `false` nghĩa là "chỉ lấy lượt KHÔNG lỗi" — khác hẳn ý "không lọc theo lỗi".
   */
  errorOnly?: boolean;
  correlationId?: string;
  requestId?: string;
  /** Tìm CHỨA, không phân biệt hoa thường, trên tiêu đề và nội dung đã render. */
  keyword?: string;
  /** ISO-8601. */
  createdFrom?: string;
  createdTo?: string;
}

export interface SendLogSearchParams extends SendLogSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Dữ liệu truyền vào dialog chi tiết. */
export interface SendLogDetailDialogData {
  detail: NotifySendLog;
  /** Gửi lại tay — facade truyền vào (dialog không inject được facade khai ở route). */
  resend?: (id: string) => import('rxjs').Observable<NotifySendLog>;
}
