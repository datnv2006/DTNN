import { PageableParams, PageResponse, ReportDialogMode } from '../../shared/dto/report-shared.dto';

/**
 * Mirror `ReportApiDto` của backend.
 *
 * `paramCodes` là danh sách CHỈ ĐỌC: backend tự trích placeholder trong `contents` mỗi lần lưu
 * (`:tenThamSo` cho SQL, `{tenThamSo}` cho REST) — người dùng không nhập tay.
 */
export interface ReportApi {
  reportApiId: number;
  code: string;
  name: string;
  description?: string | null;
  /** 1 = JSON tĩnh, 2 = SQL, 3 = REST. */
  type: number;
  contents?: string | null;
  reportConnectionId?: number | null;
  status: number;
  paramCodes?: string[];
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

export interface ApiConfigSearchCriteria {
  code?: string | null;
  name?: string | null;
  type?: number | null;
  reportConnectionId?: number | null;
  status?: number | null;
}

export type ApiConfigSearchParams = ApiConfigSearchCriteria & PageableParams;

export interface ApiConfigRequest {
  reportApiId?: number;
  code: string;
  name: string;
  description?: string;
  type: number;
  contents?: string;
  reportConnectionId?: number | null;
  status: number;
}

export type ApiConfigPageResponse = PageResponse<ReportApi>;

export interface ApiConfigFormDialogData {
  mode: ReportDialogMode;
  editData?: ReportApi;
}
