import { StatusType } from '@cdtnn-core/ui';
import { WfDraftStatus } from '../dto/process-list.dto';

/** Định dạng `{value,label}` là bắt buộc — `PaginatorProps.rowsPerPageOptions` không nhận `number[]`. */
export const WF_DRAFT_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const WF_DRAFT_DEFAULT_PAGE_SIZE = 10;

/** Khớp `WfDraftServiceImpl.PROCESS_KEY_MAX` / `NAME_MAX` phía BE. */
export const WF_DRAFT_MAX_LENGTH = {
  CODE: 255,
  NAME: 255,
} as const;

/** Bảng xếp mới-sửa-trước; khớp default sort của BE (updatedAt DESC, createdAt DESC). */
export const WF_DRAFT_DEFAULT_SORT = {
  sortField: 'updatedAt',
  sortDirection: 'DESC',
};

/** AP_DOMAIN TYPE cấp 3 lựa chọn trạng thái cho ô lọc. */
export const WF_DRAFT_STATUS_DOMAIN_TYPE = 'WF_DRAFT_STATUS';

/**
 * Dự phòng khi chưa seed AP_DOMAIN: ô lọc trạng thái vẫn có 3 lựa chọn thay vì rỗng trơn.
 * Nhãn lấy qua i18n `workflow.status.*`, không hardcode tiếng Việt ở đây.
 */
export const WF_DRAFT_STATUS_FALLBACK: WfDraftStatus[] = ['DRAFT', 'MODIFIED', 'PUBLISHED'];

export const WF_DRAFT_REQUEST_ID = {
  DEPLOY: 'WF_DRAFT_DEPLOY',
  SEARCH: 'WF_DRAFT_SEARCH',
  CREATE: 'WF_DRAFT_CREATE',
  UPDATE: 'WF_DRAFT_UPDATE',
  DELETE: 'WF_DRAFT_DELETE',
  BY_PROCESS_KEY: 'WF_DRAFT_BY_PROCESS_KEY',
  DEFINITIONS: 'WF_DRAFT_DEFINITIONS',
  ALL_ACTIVE: 'WF_DRAFT_ALL_ACTIVE',
  DOC_TYPES: 'WF_DRAFT_DOC_TYPES',
};

/**
 * Badge theo trạng thái. `StatusType` của @cdtnn-core/ui chỉ có active/disabled/danger/blue —
 * KHÔNG có 'warning' như bản gốc BCA, nên MODIFIED dùng 'blue': nó là một trạng thái bình thường
 * ("đã sửa, chờ đồng bộ"), không phải lỗi, nên không dùng 'danger'.
 */
export const WF_DRAFT_STATUS_BADGE: Record<WfDraftStatus, StatusType> = {
  PUBLISHED: 'active',
  MODIFIED: 'blue',
  DRAFT: 'disabled',
};
