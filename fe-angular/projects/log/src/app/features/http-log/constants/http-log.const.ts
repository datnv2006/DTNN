import type { StatusType } from '@cdtnn-core/ui';

/** Khoá phân biệt request cho LoadingService (interceptor bật/tắt BlockUI theo khoá này). */
export const HTTP_LOG_REQUEST_ID = {
  SEARCH: 'HTTP_LOG_SEARCH',
  DETAIL: 'HTTP_LOG_DETAIL',
} as const;

export const HTTP_LOG_DEFAULT_PAGE_SIZE = 10;

/** Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10). `cdtnn-paginator` nhận `{value,label}[]`. */
export const HTTP_LOG_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Sort mặc định — server-side, mới nhất trước. */
export const HTTP_LOG_DEFAULT_SORT = { sortField: 'startedAt', sortDirection: 'DESC' } as const;

/**
 * Khoá phụ. `startedAt` là Mongo Date, nhiều lượt gọi cùng mốc tới ms khi có tải song song;
 * thiếu tie-break là lật trang bị trùng hoặc thiếu dòng.
 */
export const HTTP_LOG_TIE_BREAK_SORT = { field: 'id', direction: 'DESC' } as const;

/**
 * Số ngày mặc định của khoảng thời gian.
 *
 * Hẹp hơn màn audit-log (7 ngày) vì `http_exchange_log` lớn hơn hẳn — đo trên DEV 2026-09-08:
 * 417.457 doc, còn `table_log` chỉ vài nghìn. Mở màn mà quét cả collection là treo trang.
 */
export const HTTP_LOG_DEFAULT_RANGE_DAYS = 1;

export const HTTP_LOG_ORIGIN = { SERVER: 'SERVER', CLIENT: 'CLIENT' } as const;

/**
 * Nhãn + màu badge cho chiều gọi. Dùng `StatusBadgeDirective` của lib, KHÔNG tô màu tay.
 * `status` phải là `StatusType` của lib (union kiểu chặt), không phải `string`.
 */
export const HTTP_LOG_ORIGIN_META: Record<string, { label: string; status: StatusType }> = {
  SERVER: { label: 'httpLog.origin.server', status: 'active' },
  CLIENT: { label: 'httpLog.origin.client', status: 'blue' },
};

/**
 * Ngưỡng "chậm" (ms) đổ vào dropdown lọc. 3000ms là mốc `logbook` của repo coi là đáng chú ý.
 */
export const HTTP_LOG_SLOW_OPTIONS: { value: number; label: string }[] = [
  { value: 500, label: '> 500ms' },
  { value: 1000, label: '> 1s' },
  { value: 3000, label: '> 3s' },
  { value: 10000, label: '> 10s' },
];
