import { RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { ExportFormat } from '../../shared/constants/report-shared.const';

export const REPORT_VIEWER_REQUEST_ID = {
  PARAMS: 'REPORT_VIEWER_PARAMS',
  REFRESH_BY: 'REPORT_VIEWER_REFRESH_BY',
  ONLINE: 'REPORT_VIEWER_ONLINE',
  OFFLINE: 'REPORT_VIEWER_OFFLINE',
  EXPORT_FILE: 'REPORT_VIEWER_EXPORT_FILE',
  INSTANCES: 'REPORT_VIEWER_INSTANCES',
  INSTANCE_CREATE: 'REPORT_VIEWER_INSTANCE_CREATE',
  INSTANCE_DETAIL: 'REPORT_VIEWER_INSTANCE_DETAIL',
  INSTANCE_ACTION: 'REPORT_VIEWER_INSTANCE_ACTION',
  INSTANCE_FILE: 'REPORT_VIEWER_INSTANCE_FILE',
} as const;

/** Tham số lọc mặc định chọn "Tất cả" khi chưa có giá trị cấu hình. */
export const REPORT_VIEWER_ALL_DEFAULT_PARAM_KEYS = new Set(['ptrangthai', 'pkybaocaotext', 'orglevel']);

export const REPORT_INSTANCE_STATUS_META = {
  DRAFT: { labelKey: 'reportViewer.instance.status.draft', badge: 'disabled' },
  PENDING: { labelKey: 'reportViewer.instance.status.pending', badge: 'blue' },
  APPROVED: { labelKey: 'reportViewer.instance.status.approved', badge: 'active' },
  REJECTED: { labelKey: 'reportViewer.instance.status.rejected', badge: 'danger' },
  CANCELLED: { labelKey: 'reportViewer.instance.status.cancelled', badge: 'danger' },
} as const;

/** Độ dài tối đa của lý do hủy — khớp kiểm tra backend (`CANCEL_REASON_MAX_LENGTH`). */
export const CANCEL_REASON_MAX_LENGTH = 500;

export const REPORT_INSTANCE_ACTION = {
  VIEW_DETAIL: 'viewDetail',
  APPROVE: 'approve',
  REJECT: 'reject',
  SUBMIT: 'submit',
  DELETE: 'delete',
  CANCEL: 'cancel',
} as const;

/**
 * Thao tác theo trạng thái — prototype `gao-xuat-kho/script.js:106-108`. Hủy bản Đã duyệt chỉ hiện khi backend trả
 * `canCancel` (báo cáo bật `reportView.cancel`, người xem là cấp trên trực tiếp có vai ký).
 */
export const REPORT_INSTANCE_ROW_ACTIONS: {
  DRAFT: RowActionMenuItem[];
  PENDING: RowActionMenuItem[];
  APPROVED_CANCELLABLE: RowActionMenuItem[];
  DEFAULT: RowActionMenuItem[];
} = {
  DRAFT: [
    { labelKey: 'reportViewer.instance.action.viewDetail', icon: 'pi pi-eye', action: REPORT_INSTANCE_ACTION.VIEW_DETAIL },
    { labelKey: 'reportViewer.instance.action.submit', icon: 'pi pi-send', action: REPORT_INSTANCE_ACTION.SUBMIT },
    { labelKey: 'reportViewer.instance.action.delete', icon: 'pi pi-trash', action: REPORT_INSTANCE_ACTION.DELETE },
  ],
  PENDING: [
    { labelKey: 'reportViewer.instance.action.viewDetail', icon: 'pi pi-eye', action: REPORT_INSTANCE_ACTION.VIEW_DETAIL },
    { labelKey: 'reportViewer.instance.action.approve', icon: 'pi pi-check', action: REPORT_INSTANCE_ACTION.APPROVE },
    { labelKey: 'reportViewer.instance.action.reject', icon: 'pi pi-times', action: REPORT_INSTANCE_ACTION.REJECT },
  ],
  APPROVED_CANCELLABLE: [
    { labelKey: 'reportViewer.instance.action.viewDetail', icon: 'pi pi-eye', action: REPORT_INSTANCE_ACTION.VIEW_DETAIL },
    { labelKey: 'reportViewer.instance.action.cancel', icon: 'pi pi-ban', action: REPORT_INSTANCE_ACTION.CANCEL },
  ],
  DEFAULT: [
    { labelKey: 'reportViewer.instance.action.viewDetail', icon: 'pi pi-eye', action: REPORT_INSTANCE_ACTION.VIEW_DETAIL },
  ],
};

/** Nút xuất hiện trên thanh công cụ, kèm cờ trên `REPORT_CONFIG` quyết định ẩn/hiện. */
export const EXPORT_BUTTONS: { format: ExportFormat; labelKey: string; flag: string }[] = [
  { format: 'pdf', labelKey: 'reportViewer.action.exportPdf', flag: 'exportPdf' },
  { format: 'xlsx', labelKey: 'reportViewer.action.exportXlsx', flag: 'exportExcel' },
  { format: 'xls', labelKey: 'reportViewer.action.exportXls', flag: 'exportXls' },
  { format: 'docx', labelKey: 'reportViewer.action.exportDocx', flag: 'exportDoc' },
  { format: 'csv', labelKey: 'reportViewer.action.exportCsv', flag: 'exportCsv' },
];

/** Trần độ dài ghi chú khi đẩy hàng đợi xuất nền — khớp cột `NOTE VARCHAR2(500)`. */
export const OFFLINE_NOTE_MAX_LENGTH = 500;
