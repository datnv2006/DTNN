/**
 * Một dòng danh sách — map `HttpExchangeLogRes` của `library/fis-logging-processor`
 * (Mongo `http_exchange_log`).
 *
 * CỐ Ý không có `requestHeaders`/`requestBody`/`responseHeaders`/`responseBody`: backend không
 * trả 4 field đó ở API `/search` — chúng vừa nặng vừa chứa Authorization và dữ liệu nghiệp vụ.
 * Muốn xem thì mở popup chi tiết.
 */
export interface HttpLog {
  /** = `correlationId` của Logbook, duy nhất TỪNG LƯỢT gọi. */
  id: string;
  /** `SERVER` = có người gọi vào service; `CLIENT` = service gọi ra bên thứ 3. */
  origin: string;
  /**
   * Mã request nghiệp vụ. KHÔNG duy nhất: 1 `requestId` = 1 lượt inbound + N lượt outbound.
   * Đây là khoá để nối trọn vết một request, không phải khoá của bản ghi.
   */
  requestId: string | null;
  appName: string | null;
  method: string | null;
  scheme: string | null;
  host: string | null;
  port: number | null;
  path: string | null;
  query: string | null;
  status: number | null;
  durationMs: number | null;
  username: string | null;
  remoteAddr: string | null;
  targetService: string | null;
  startedAt: string | null;
  endedAt: string | null;
  hasError: boolean | null;
}

/**
 * Chi tiết ĐẦY ĐỦ — backend `HttpExchangeLogDetailRes`. Có cả 2 chiều của cùng lượt gọi.
 *
 * ⚠️ Backend **bỏ hẳn field null** khỏi JSON (Jackson NON_NULL), nên `| null` ở dưới thực tế còn
 * có thể tới dưới dạng **thiếu field** (`undefined`). Đo trên DEV 2026-09-09: một bản ghi 500
 * không có `tenantId`, `targetService`, `error`.
 *
 * Vì vậy mọi chỗ đọc đều đi qua `detail?.x` rồi `display(...)` — đừng đọc thẳng
 * `detail.targetService.length`.
 */
export interface HttpLogDetail extends HttpLog {
  hostName: string | null;
  hostIp: string | null;
  tenantId: string | null;
  requestHeaders: string | null;
  requestBody: string | null;
  responseHeaders: string | null;
  responseBody: string | null;
  error: string | null;
}

/** Điều kiện lọc — khớp `HttpExchangeLogFilterRequest`. */
export interface HttpLogSearchCriteria {
  origin?: string;
  appName?: string;
  host?: string;
  port?: number;
  /** Khớp CHỨA, không phân biệt hoa thường. */
  path?: string;
  method?: string;
  status?: number;
  /** `true` = chỉ lấy lượt lỗi (status >= 400 hoặc có `error`). */
  errorOnly?: boolean;
  requestId?: string;
  /** `yyyy-MM-ddTHH:mm:ss` — backend nhận `LocalDateTime`, KHÔNG nhận chuỗi có `Z`. */
  startedAtFrom?: string;
  startedAtTo?: string;
  /** Chỉ lấy lượt chậm hơn ngưỡng này (ms) — tìm điểm nghẽn. */
  minDurationMs?: number;
}

export interface HttpLogSearchParams extends HttpLogSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface HttpLogPageResponse {
  content: HttpLog[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}
