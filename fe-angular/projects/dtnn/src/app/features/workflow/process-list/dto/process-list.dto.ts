/** Trạng thái bản thiết kế quy trình — khớp AppConstants.WfDraftStatus phía BE. */
export type WfDraftStatus = 'DRAFT' | 'MODIFIED' | 'PUBLISHED';

/** Một dòng trong danh sách quy trình. KHÔNG kèm bpmnXml (BE cố ý không trả trong search). */
export interface WfDraft {
  id: number;
  processKey: string;
  name: string;
  description?: string | null;
  draftStatus?: WfDraftStatus | null;
  status?: number | null;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/** Chi tiết 1 quy trình — có bpmnXml, dùng cho designer mở sửa/xem. */
export interface WfDraftDetail extends WfDraft {
  bpmnXml: string;
}

/** Payload lưu quy trình. BE upsert theo processKey. */
export interface WfDraftRequest {
  processKey: string;
  name: string;
  description?: string | null;
  bpmnXml: string;
}

export interface WfDraftSearchCriteria {
  /** Tìm nhanh — backend quét gộp `processKey` OR `name` (`WfDraftSpecification.hasKeyword`). */
  keyword?: string | null;
  code?: string | null;
  name?: string | null;
  draftStatus?: WfDraftStatus | null;
}

export interface WfDraftSearchParams extends WfDraftSearchCriteria {
  /** 1-based — BE trừ 1 (backend/CLAUDE.md §13). */
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface WfDraftPageResponse {
  content: WfDraft[];
  pageNumber: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
  numberOfElements: number;
}

/**
 * Một process definition đang nằm trong engine Flowable (bản mới nhất của mỗi khoá).
 * Khớp `com.fis.bpm.deploy.model.ProcessDefinitionView` phía bpm-service.
 */
export interface ProcessDefinitionView {
  id: string;
  /** `ACT_RE_PROCDEF.KEY_` — duy nhất TOÀN CỤC, không phân biệt nhập/xuất/QLCL. */
  key: string;
  name: string;
  version: number;
}

/** Một loại chứng từ (`DOC_TYPE`) cho ô chọn "Loại chứng từ" của designer. */
export interface DocTypeOption {
  code: string;
  name: string;
}

/** Chế độ của trang designer, điều khiển bằng query param `mode`. */
export type ProcessViewMode = 'list' | 'create' | 'update' | 'detail';
