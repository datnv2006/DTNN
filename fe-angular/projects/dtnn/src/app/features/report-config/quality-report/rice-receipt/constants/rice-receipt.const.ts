import { StatusType } from '@cdtnn-core/ui';

/** Hằng của màn Báo cáo chất lượng gạo nhập kho. */

/** Mã báo cáo trong `REPORT_CONFIG.CODE`; cũng là mã chức năng để kiểm quyền (`*cdtnnHasPermission`). */
export const RICE_RECEIPT_REPORT_CODE = 'CLGNK';

/** Khóa i18n của tên báo cáo — dùng trong tiêu đề màn, tiêu đề khung xem và câu xác nhận. */
export const RICE_RECEIPT_REPORT_NAME_KEY = 'riceReceiptReport.name';

/**
 * Báo cáo có MÀN RIÊNG thay cho màn Xem/Xuất báo cáo dùng chung: mã báo cáo → đường dẫn.
 *
 * Menu Báo cáo dựng động từ backend và mặc định trỏ mọi lá về `/report/viewer/{mã}`; lá nào có mã ở đây
 * thì `dtnn-layout.component.ts` trỏ sang đường dẫn tương ứng.
 */
export const QUALITY_REPORT_CUSTOM_ROUTES: Record<string, string> = {
  CLGNK: '/report/quality/rice-receipt',
};

export const QUALITY_REPORT_REQUEST_ID = {
  UNITS: 'QUALITY_REPORT_UNITS',
  SEARCH: 'QUALITY_REPORT_SEARCH',
  PREVIEW: 'QUALITY_REPORT_PREVIEW',
  CHECK_CREATE: 'QUALITY_REPORT_CHECK_CREATE',
  CREATE: 'QUALITY_REPORT_CREATE',
  FILE: 'QUALITY_REPORT_FILE',
  EXPORT: 'QUALITY_REPORT_EXPORT',
  DELETE: 'QUALITY_REPORT_DELETE',
} as const;

/**
 * Cấp đơn vị được lập báo cáo, xếp từ trên xuống: Cục / Chi cục / Điểm kho / Kho. Backend đọc cấp từ
 * `SYNC_ORG_UNIT.ORG_LEVEL` rồi trả về bằng các mã này.
 */
export const UNIT_LEVELS = ['DEPT', 'BRANCH', 'SITE', 'BUILDING'] as const;

export const UNIT_LEVEL_LABEL_KEY: Record<(typeof UNIT_LEVELS)[number], string> = {
  DEPT: 'qualityReport.level.dept',
  BRANCH: 'qualityReport.level.branch',
  SITE: 'qualityReport.level.site',
  BUILDING: 'qualityReport.level.building',
};

/** Trạng thái duyệt của một bản báo cáo: nhãn i18n và màu badge. */
export const APPROVAL_STATUS_META: Record<string, { labelKey: string; badge: StatusType }> = {
  DRAFT: { labelKey: 'qualityReport.status.draft', badge: 'disabled' },
  PENDING: { labelKey: 'qualityReport.status.pending', badge: 'blue' },
  APPROVED: { labelKey: 'qualityReport.status.approved', badge: 'active' },
  REJECTED: { labelKey: 'qualityReport.status.rejected', badge: 'danger' },
  CANCELLED: { labelKey: 'qualityReport.status.cancelled', badge: 'disabled' },
};

/** Thứ tự các trạng thái trong ô lọc Trạng thái. */
export const APPROVAL_STATUS_ORDER = ['DRAFT', 'PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'] as const;

/**
 * Loại danh mục dùng chung (`AP_DOMAIN`) cấp nhãn cho ba ô của màn, theo tài liệu BA: Trạng thái, Cấp đơn
 * vị, Kỳ báo cáo. Danh mục rỗng hoặc lỗi thì màn dùng nhãn dự phòng của từ điển.
 */
export const QUALITY_REPORT_DOMAIN_TYPE = {
  STATUS: 'APPSTATUS',
  LEVEL: 'UNITLEVEL',
  PERIOD: 'CHUKYBC',
  BATCH: 'DOTNHAP',
} as const;

/** Danh mục `APPSTATUS` dùng mã số, backend trả trạng thái dạng chữ — ánh xạ cố định giữa hai bộ mã. */
export const APPROVAL_STATUS_DOMAIN_CODE: Record<(typeof APPROVAL_STATUS_ORDER)[number], string> = {
  DRAFT: '0',
  PENDING: '1',
  REJECTED: '2',
  APPROVED: '3',
  CANCELLED: '4',
};

/** Danh mục `UNITLEVEL` dùng mã số 1 → 6; màn chỉ lấy 4 cấp lập báo cáo, bỏ 5 (Ngăn) và 6 (Lô). */
export const UNIT_LEVEL_DOMAIN_CODE: Record<(typeof UNIT_LEVELS)[number], string> = {
  DEPT: '1',
  BRANCH: '2',
  SITE: '3',
  BUILDING: '4',
};

/** Khóa i18n của nhãn dự phòng cho kỳ Năm. */
export const PERIOD_YEAR_LABEL_KEY = 'qualityReport.period.year';

/** Nguồn số liệu ứng với hai checkbox của màn hình chính. */
export const REPORT_SOURCE = {
  SYSTEM: 'SYSTEM',
  SIGNED: 'SIGNED',
} as const;

/** Kỳ báo cáo: hiện chỉ có kỳ Năm (mã `N` — đúng giá trị backend ghi vào tham số `CHUKYBC`). */
export const PERIOD_TYPE_YEAR = 'N';

/** Tên tham số của biểu mẫu mà người dùng nhập; khớp `QualityReportConstants.Parameter` bên backend. */
export const REPORT_PARAM = {
  PERIOD_TYPE: 'CHUKYBC',
  YEAR: 'NAM',
  BATCH: 'DOT_NHAP',
} as const;

/** Bản Dự thảo chưa có file "hiện hành" nên phải hỏi bản chưa ký; hỏi `current` backend trả 404. */
export const FILE_VARIANT = {
  UNSIGNED: 'unsigned',
  CURRENT: 'current',
} as const;

/** Khóa i18n của từng lỗi nhập liệu E-01, E-02 — nguyên văn thông báo nằm ở từ điển. */
export const CRITERIA_ERROR_MESSAGE_KEY = {
  E01: 'qualityReport.validation.periodRequired',
  E02: 'qualityReport.validation.batchRequired',
} as const;

export const QUALITY_REPORT_ROW_ACTION = {
  VIEW_DETAIL: 'viewDetail',
  DELETE: 'delete',
  SUBMIT: 'submit',
  APPROVE: 'approve',
  REJECT: 'reject',
  CANCEL: 'cancel',
} as const;

/** Độ dài tối đa của Lý do từ chối / Lý do hủy (BA chung: 500 ký tự); backend kiểm tra lại. */
export const REASON_MAX_LENGTH = 500;

/** Loại popup lý do: Từ chối bản Chờ duyệt, hoặc Hủy bản Đã duyệt. */
export type ReasonKind = 'reject' | 'cancel';

/** Khóa i18n của popup lý do theo loại; thông báo thiếu lý do theo BA / spec (E-15, E-18). */
export const REASON_DIALOG_TEXT: Record<ReasonKind, { title: string; label: string; placeholder: string; required: string }> = {
  reject: {
    title: 'qualityReport.reason.rejectTitle',
    label: 'qualityReport.reason.rejectLabel',
    placeholder: 'qualityReport.reason.rejectPlaceholder',
    required: 'qualityReport.reason.rejectRequired',
  },
  cancel: {
    title: 'qualityReport.reason.cancelTitle',
    label: 'qualityReport.reason.cancelLabel',
    placeholder: 'qualityReport.reason.cancelPlaceholder',
    required: 'qualityReport.reason.cancelRequired',
  },
};
