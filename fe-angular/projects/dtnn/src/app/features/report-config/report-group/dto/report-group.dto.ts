import { PageableParams, PageResponse, ReportDialogMode } from '../../shared/dto/report-shared.dto';

/** Mirror `ReportGroupDto` của backend. `parentName` là field read-only service điền thêm. */
export interface ReportGroup {
  reportGroupId: number;
  code: string;
  name: string;
  description?: string | null;
  parentId?: number | null;
  parentName?: string | null;
  status: number;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

export interface ReportGroupSearchCriteria {
  code?: string | null;
  name?: string | null;
  status?: number | null;
}

export type ReportGroupSearchParams = ReportGroupSearchCriteria & PageableParams;

export interface ReportGroupRequest {
  reportGroupId?: number;
  code: string;
  name: string;
  description?: string;
  parentId?: number | null;
  status: number;
}

export type ReportGroupPageResponse = PageResponse<ReportGroup>;

export interface ReportGroupFormDialogData {
  mode: ReportDialogMode;
  editData?: ReportGroup;
}
