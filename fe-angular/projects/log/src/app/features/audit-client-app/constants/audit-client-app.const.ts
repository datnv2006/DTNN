import type { StatusType } from '@cdtnn-core/ui';

/** Khoá `HttpContext` để interceptor bật/tắt BlockUI theo từng lời gọi. */
export const AUDIT_CLIENT_APP_REQUEST_ID = {
  SEARCH: 'AUDIT_CLIENT_APP_SEARCH',
  LIST: 'AUDIT_CLIENT_APP_LIST',
  DETAIL: 'AUDIT_CLIENT_APP_DETAIL',
  SAVE: 'AUDIT_CLIENT_APP_SAVE',
  DELETE: 'AUDIT_CLIENT_APP_DELETE',
} as const;

export const AUDIT_CLIENT_APP_STATUS = { ACTIVE: 1, INACTIVE: 0 } as const;

/**
 * Mã app của chính các service nội bộ DTNN — backend cấm ngừng dùng/xoá. FE chỉ ẩn nút Xóa cho đỡ
 * bấm hụt; luật chính vẫn ở backend (nó trả message, interceptor toast).
 */
export const AUDIT_CLIENT_APP_INTERNAL_CODE = 'FPT';

/** Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10). */
export const AUDIT_CLIENT_APP_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

export const AUDIT_CLIENT_APP_DEFAULT_PAGE_SIZE = 10;

/** Sort mặc định + tie-break `id` (Oracle DATE chỉ tới giây → lật trang trùng/bỏ dòng). */
export const AUDIT_CLIENT_APP_DEFAULT_SORT = { sortField: 'updatedAt', sortDirection: 'DESC' } as const;
export const AUDIT_CLIENT_APP_TIE_BREAK_SORT = { field: 'id', direction: 'DESC' } as const;

/** Độ dài theo luật backend. */
export const AUDIT_CLIENT_APP_MAX_LENGTH = {
  appCode: 50,
  appName: 200,
  description: 1000,
  keyword: 100,
} as const;

/** Mã ứng dụng: A-Z, 0-9, `_`; 2..50 ký tự. */
export const AUDIT_CLIENT_APP_CODE_PATTERN = /^[A-Z0-9_]{2,50}$/;

export const AUDIT_CLIENT_APP_STATUS_META: Record<number, { label: string; status: StatusType }> = {
  1: { label: 'auditClientApp.status.active', status: 'active' },
  0: { label: 'auditClientApp.status.inactive', status: 'disabled' },
};
