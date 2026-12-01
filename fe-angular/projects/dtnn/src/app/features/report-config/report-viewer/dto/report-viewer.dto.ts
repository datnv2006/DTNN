import { PageResponse, ReportOption } from '../../shared/dto/report-shared.dto';
import { ReportParameter } from '../../report-management/dto/report-parameter.dto';

/**
 * Mirror `ReportFormDto` — mô tả đủ để dựng form tham số ĐỘNG cho một báo cáo.
 *
 * `groupPath` là đường dẫn tổ tiên (gốc → nhóm hiện tại) để hiển thị breadcrumb.
 */
export interface ReportForm {
  reportConfigId: number;
  code: string;
  name: string;
  labelWidth?: string | null;
  apiCallable?: number | null;
  exportOnline?: number | null;
  exportOffline?: number | null;
  viewExport?: number | null;
  exportPdf?: number | null;
  exportExcel?: number | null;
  exportXls?: number | null;
  exportDoc?: number | null;
  exportCsv?: number | null;
  scriptValidate?: string | null;
  groupPath?: ReportOption[];
  params: ReportParameter[];
}

/** Một dòng option do nguồn API trả về cho tham số dạng chọn. */
export type ParamOptionRow = Record<string, unknown>;

/** Yêu cầu xuất nền (`OfflineExportRequest`). */
export interface OfflineExportRequest {
  params: Record<string, unknown>;
  note?: string;
}

/** Một mục trong danh mục báo cáo bên trái màn Xem/Xuất. */
export interface ReportCatalogItem {
  reportConfigId: number;
  code: string;
  name: string;
}

/** Một bản báo cáo đã lập, trả về từ `/report-instance/search`. */
export interface ReportInstance {
  reportInstanceId: number;
  reportConfigId: number;
  reportCode?: string | null;
  params: Record<string, unknown>;
  orgId?: number | null;
  orgName?: string | null;
  periodType?: string | null;
  /** FE dựng: tên kỳ (AP_DOMAIN `REPPERIOD`) cho cột Kỳ báo cáo. */
  periodLabel?: string;
  /** FE dựng: Thời gian định dạng theo kỳ (`formatPeriodTime`). */
  timeLabel?: string;
  time?: string | null;
  approvalStatus: string;
  rejectReason?: string | null;
  createdUserName?: string | null;
  createdUserPosition?: string | null;
  createdBy?: string | null;
  createdAt?: string | null;
  approvedAt?: string | null;
  updatedAt?: string | null;
  hasUnsignedFile: boolean;
  hasCurrentFile: boolean;
  /** Backend: người đang xem là người được giao bước đang chờ ⇒ được Phê duyệt / Từ chối. */
  canSign?: boolean | null;
  /** Backend: người đang xem được Hủy bản Đã duyệt này. */
  canCancel?: boolean | null;
  /** Lý do hủy của bản đã Hủy. */
  cancelReason?: string | null;
  // Cột Bảng T2 — backend chỉ trả khi báo cáo bật `reportView.performerColumns`.
  /** Mã đơn vị lập. */
  orgCode?: string | null;
  /** Người tác động cuối (chưa có thì người lập): "tên đăng nhập - Họ tên". */
  performerName?: string | null;
  /** Thời điểm tác động cuối, `dd/MM/yyyy HH:mm:ss`. */
  performedAt?: string | null;
  /** Chức vụ của người thực hiện. */
  performerPosition?: string | null;
  /** Lý do từ chối / hủy (chỉ bản Từ chối / Hủy). */
  reason?: string | null;
  /** FE dựng: nội dung cột "Lý do hủy/từ chối" ("—" khi trống). */
  reasonText?: string;
}

export type ReportInstancePageResponse = PageResponse<ReportInstance>;

/** Body `POST /report-instance/create`. */
export interface ReportInstanceCreateRequest {
  reportConfigId: number;
  orgId: number | null;
  orgName: string | null;
  params: Record<string, unknown>;
}

/** Bản PDF của một bản đã lập: chưa ký (lúc lập) hoặc hiện hành (sau mỗi bước ký). */
export type ReportInstanceFileVariant = 'unsigned' | 'current';
