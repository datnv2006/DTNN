import { PageableParams, PageResponse, ReportDialogMode } from '../../shared/dto/report-shared.dto';

/**
 * Mirror `ReportConfigDto` của backend.
 *
 * `designTemplate` là nội dung `.jrxml`: API danh sách trả `null` (payload nhẹ), API chi tiết mới
 * đọc từ kho lưu trữ. Gửi lên rỗng khi SỬA = giữ nguyên template cũ.
 */
export interface ReportConfig {
  reportConfigId: number;
  reportGroupId?: number | null;
  reportConnectionId?: number | null;
  code: string;
  name: string;
  description?: string | null;
  exportOnline?: number | null;
  exportOffline?: number | null;
  viewExport?: number | null;
  exportPdf?: number | null;
  exportExcel?: number | null;
  exportXls?: number | null;
  exportDoc?: number | null;
  exportCsv?: number | null;
  scriptValidate?: string | null;
  /** Quy trình duyệt Flowable — chưa có ô nhập, chỉ giữ nguyên khi sửa (backend gán thẳng từ DTO). */
  flowableProcessKey?: string | null;
  /** Mẫu mã bản báo cáo, vd `CLGXK/{NNN}/{yyyy}/{orgCode}-{department}`. */
  codePattern?: string | null;
  /** Phạm vi đánh số {N…}: GLOBAL · ORG · ORG_PERIOD. */
  codeSeqScope?: string | null;
  /** Cấp đơn vị thấp nhất được lập — mã AP_DOMAIN `WAREHOUSE_LEVEL` (vd `BUILDING` = Kho). */
  lowestOrgLevel?: string | null;
  labelWidth?: string | null;
  apiCallable?: number | null;
  /** 1 = chặn Lập báo cáo trùng (cùng đơn vị + cùng giá trị tham số popup Lập; Từ chối không tính). */
  checkDuplicate?: number | null;
  dataExportMode?: number | null;
  templateObjectKey?: string | null;
  designTemplate?: string | null;
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

export interface ReportConfigSearchCriteria {
  code?: string | null;
  name?: string | null;
  reportGroupId?: number | null;
  reportConnectionId?: number | null;
  status?: number | null;
}

export type ReportConfigSearchParams = ReportConfigSearchCriteria & PageableParams;

export type ReportConfigRequest = Omit<
  ReportConfig,
  'reportConfigId' | 'templateObjectKey' | 'createdBy' | 'createdAt' | 'updatedBy' | 'updatedAt'
> & {
  reportConfigId?: number;
};

export type ReportConfigPageResponse = PageResponse<ReportConfig>;

export interface ReportConfigFormDialogData {
  mode: ReportDialogMode;
  editData?: ReportConfig;
}

/** Một dòng nhật ký thay đổi định nghĩa báo cáo (`ReportConfigHistoryDto`). */
export interface ReportConfigHistory {
  reportConfigHistoryId: number;
  reportConfigId?: number | null;
  reportGroupId?: number | null;
  reportConnectionId?: number | null;
  code?: string | null;
  name?: string | null;
  description?: string | null;
  exportOnline?: number | null;
  exportOffline?: number | null;
  status?: number | null;
  issueDatetime?: string | null;
  userName?: string | null;
  action?: string | null;
}
