import { StatusType } from '@cdtnn-core/ui';

export const EXPORT_HISTORY_REQUEST_ID = {
  SEARCH: 'REPORT_EXPORT_HISTORY_SEARCH',
  DOWNLOAD: 'REPORT_EXPORT_HISTORY_DOWNLOAD',
} as const;

export const EXPORT_HISTORY_DEFAULT_SORT = {
  sortField: 'requestedDatetime',
  sortDirection: 'DESC',
} as const;

/** Trạng thái job xuất nền — khớp hằng `STATUS_*` của entity `ReportExportHistory`. */
export const EXPORT_JOB_STATUS = {
  PENDING: 0,
  PROCESSING: 1,
  DONE: 2,
  ERROR: 3,
} as const;

/**
 * Nhãn + màu badge theo trạng thái job.
 *
 * Dùng `cmmStatusBadge`, KHÔNG tự tô màu chữ trong template (Rule §11.9). `StatusType` của
 * `@cdtnn-core/ui` là union ĐÓNG gồm đúng 4 giá trị — chờ/đang chạy đều dùng `blue` vì thư viện
 * chưa có tông riêng cho trạng thái trung gian.
 */
export const EXPORT_JOB_STATUS_META: Record<number, { labelKey: string; badge: StatusType }> = {
  [EXPORT_JOB_STATUS.PENDING]: { labelKey: 'exportHistory.status.pending', badge: 'disabled' },
  [EXPORT_JOB_STATUS.PROCESSING]: { labelKey: 'exportHistory.status.processing', badge: 'blue' },
  [EXPORT_JOB_STATUS.DONE]: { labelKey: 'exportHistory.status.done', badge: 'active' },
  [EXPORT_JOB_STATUS.ERROR]: { labelKey: 'exportHistory.status.error', badge: 'danger' },
};

export const EXPORT_JOB_STATUS_OPTION_KEYS = [
  { labelKey: 'exportHistory.status.pending', value: EXPORT_JOB_STATUS.PENDING },
  { labelKey: 'exportHistory.status.processing', value: EXPORT_JOB_STATUS.PROCESSING },
  { labelKey: 'exportHistory.status.done', value: EXPORT_JOB_STATUS.DONE },
  { labelKey: 'exportHistory.status.error', value: EXPORT_JOB_STATUS.ERROR },
];

/** Độ dài theo ĐÚNG cột DB (`database-design.md` §4·G, bảng REPORT_EXPORT_HISTORY). */
export const EXPORT_HISTORY_MAX_LENGTH = {
  REPORT_CODE: 50,
  REPORT_NAME: 250,
  NOTE: 500,
} as const;
