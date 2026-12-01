import type { StatusType } from '@cdtnn-core/ui';
import { NOTIFY_SEND_STATUS } from '@core/api.notify.const';

/** Khoá phân biệt request cho LoadingService (interceptor bật/tắt BlockUI theo khoá này). */
export const SEND_LOG_REQUEST_ID = {
  SEARCH: 'SEND_LOG_SEARCH',
  RESEND: 'SEND_LOG_RESEND',
} as const;

export const SEND_LOG_DEFAULT_PAGE_SIZE = 10;

/** Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10). `cdtnn-paginator` nhận `{value,label}[]`. */
export const SEND_LOG_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Sort mặc định — server-side, mới nhất trước. */
export const SEND_LOG_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' } as const;

/**
 * Số ngày mặc định của khoảng thời gian.
 *
 * `notify_send_log` sinh 1 document cho MỖI (người nhận × kênh) và mỗi document chứa nội dung đã
 * render — nó to nhanh hơn `http_exchange_log` (đã lên 444k doc trên DEV). Mở màn mà không giới
 * hạn thời gian là quét cả collection.
 *
 * Cũng là lý do nên luôn có khoảng thời gian khi dùng ô tìm kiếm: tìm CHỨA + không phân biệt hoa
 * thường thì không index nào phục vụ được, backend quét toàn bộ.
 */
export const SEND_LOG_DEFAULT_RANGE_DAYS = 7;

/**
 * Nhãn + màu badge cho từng trạng thái. Dùng `StatusBadgeDirective` của lib, KHÔNG tô màu tay.
 * `status` phải là `StatusType` của lib (union kiểu chặt), không phải `string`.
 *
 * Chỉ `SENT` là xanh. 5 trạng thái còn lại đều là "thông báo KHÔNG đến người nhận" nên đều phải
 * nhìn thấy ngay là có vấn đề — `NO_TEMPLATE`/`UNSUPPORTED_CHANNEL` để `disabled` (chưa cấu hình
 * / chưa dựng hạ tầng, không phải sự cố), còn `FAILED`/`RENDER_ERROR`/`NO_ADDRESS` là `danger`.
 */
export const SEND_LOG_STATUS_META: Record<string, { label: string; status: StatusType }> = {
  [NOTIFY_SEND_STATUS.SENT]: { label: 'sendLog.status.sent', status: 'active' },
  [NOTIFY_SEND_STATUS.FAILED]: { label: 'sendLog.status.failed', status: 'danger' },
  // Chưa tới người nhận nhưng hệ thống còn đang gửi lại — không đỏ, không xanh.
  [NOTIFY_SEND_STATUS.RETRYING]: { label: 'sendLog.status.retrying', status: 'blue' },
  [NOTIFY_SEND_STATUS.RENDER_ERROR]: { label: 'sendLog.status.renderError', status: 'danger' },
  [NOTIFY_SEND_STATUS.NO_ADDRESS]: { label: 'sendLog.status.noAddress', status: 'danger' },
  [NOTIFY_SEND_STATUS.NO_TEMPLATE]: { label: 'sendLog.status.noTemplate', status: 'disabled' },
  [NOTIFY_SEND_STATUS.UNSUPPORTED_CHANNEL]: {
    label: 'sendLog.status.unsupportedChannel',
    status: 'disabled',
  },
};

/**
 * Nhãn + màu badge cho kênh gửi. `MOBILE` để `disabled` vì kênh đó CHƯA gửi được (thiếu
 * credential FCM) — nhìn bảng là thấy ngay, không phải mở từng dòng mới biết.
 */
export const SEND_LOG_CHANNEL_META: Record<string, { label: string; status: StatusType }> = {
  EMAIL: { label: 'sendLog.channel.email', status: 'blue' },
  SMS: { label: 'sendLog.channel.sms', status: 'blue' },
  WEB: { label: 'sendLog.channel.web', status: 'active' },
  MOBILE: { label: 'sendLog.channel.mobile', status: 'disabled' },
};

/**
 * Danh sách trạng thái đổ vào dropdown lọc.
 *
 * Thứ tự cố ý: `SENT` trước, rồi 5 trạng thái không-gửi. Nhãn là KHOÁ i18n, phải `instant()`
 * trước khi truyền cho `cmm-select` — component đó nhận chuỗi thô cho `optionLabel`, không chạy
 * pipe `translate`.
 */
export const SEND_LOG_STATUS_OPTIONS: { labelKey: string; value: string }[] = [
  { labelKey: 'sendLog.status.sent', value: NOTIFY_SEND_STATUS.SENT },
  { labelKey: 'sendLog.status.failed', value: NOTIFY_SEND_STATUS.FAILED },
  { labelKey: 'sendLog.status.retrying', value: NOTIFY_SEND_STATUS.RETRYING },
  { labelKey: 'sendLog.status.renderError', value: NOTIFY_SEND_STATUS.RENDER_ERROR },
  { labelKey: 'sendLog.status.noAddress', value: NOTIFY_SEND_STATUS.NO_ADDRESS },
  { labelKey: 'sendLog.status.noTemplate', value: NOTIFY_SEND_STATUS.NO_TEMPLATE },
  {
    labelKey: 'sendLog.status.unsupportedChannel',
    value: NOTIFY_SEND_STATUS.UNSUPPORTED_CHANNEL,
  },
];

/** Kênh có gửi lại (tự động + nút Gửi lại). WEB ghi hộp thư nội bộ — không có lỗi tạm thời để gửi lại. */
export const SEND_LOG_RETRY_CHANNELS: readonly string[] = ['EMAIL', 'SMS', 'MOBILE'];
