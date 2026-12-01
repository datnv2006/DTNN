import { PageableParams, PageResponse } from '../../shared/dto/report-shared.dto';

/** Mirror `ReportExportHistoryDto` của backend. */
export interface ReportExportHistory {
  reportExportHistoryId: number;
  reportConfigId?: number | null;
  reportCode: string;
  reportName: string;
  docType: string;
  note?: string | null;
  /** 0 = chờ, 1 = đang xử lý, 2 = thành công, 3 = lỗi. */
  status: number;
  objectKey?: string | null;
  fileName?: string | null;
  fileSize?: number | null;
  errorMessage?: string | null;
  userName?: string | null;
  /** Chuỗi ISO do backend sinh — hiển thị qua `formatDate(..., true)`. */
  requestedDatetime?: string | null;
  finishedDatetime?: string | null;
}

export interface ExportHistorySearchCriteria {
  reportCode?: string | null;
  reportName?: string | null;
  note?: string | null;
  status?: number | null;
  reportConfigId?: number | null;
}

export type ExportHistorySearchParams = ExportHistorySearchCriteria & PageableParams;

export type ExportHistoryPageResponse = PageResponse<ReportExportHistory>;
