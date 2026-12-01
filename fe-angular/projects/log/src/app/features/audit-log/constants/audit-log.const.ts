import type { StatusType } from '@cdtnn-core/ui';

/** Khoá phân biệt request cho LoadingService (interceptor bật/tắt BlockUI theo khoá này). */
export const AUDIT_LOG_REQUEST_ID = {
  SEARCH: 'AUDIT_LOG_SEARCH',
  DETAIL: 'AUDIT_LOG_DETAIL',
} as const;

export const AUDIT_LOG_DEFAULT_PAGE_SIZE = 10;

/**
 * Rule §11.5: options 10/20/50/100 (bỏ 5 — chốt 28/10).
 * `cdtnn-paginator` nhan `{value,label}[]`, KHONG nhan `number[]`.
 */
export const AUDIT_LOG_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Sort mặc định — server-side, mới nhất trước. */
export const AUDIT_LOG_DEFAULT_SORT = { sortField: 'actionDate', sortDirection: 'DESC' } as const;

/**
 * Khoá phụ. `ACTION_DATE` là Oracle DATE / Mongo Date theo giây, nhiều dòng cùng giá trị;
 * thiếu tie-break là lật trang bị trùng hoặc thiếu dòng.
 */
export const AUDIT_LOG_TIE_BREAK_SORT = { field: 'id', direction: 'DESC' } as const;

/** Số ngày mặc định của khoảng thời gian. Log rất lớn — KHÔNG cho query toàn bộ collection. */
export const AUDIT_LOG_DEFAULT_RANGE_DAYS = 7;

/**
 * Nhan + mau badge cho loai thao tac. Dung `StatusBadgeDirective` cua lib, KHONG to mau tay —
 * doi giao dien ve sau chi sua o lib.
 *
 * `status` phai la `StatusType` cua lib (union kieu chat), khong phai `string`.
 * 3 loai 3 mau: Them moi xanh la (`active`) · Cap nhat xanh duong (`blue`) · Xoa do (`danger`).
 */
export const AUDIT_ACTION_META: Record<string, { label: string; status: StatusType }> = {
  INSERT: { label: 'auditLog.action.insert', status: 'active' },
  UPDATE: { label: 'auditLog.action.update', status: 'blue' },
  DELETE: { label: 'auditLog.action.delete', status: 'danger' },
};

/** Dung chung cho luoi + popup chi tiet. Ma la (ngoai 3 loai) hien nguyen ma, badge xam. */
export function auditActionMeta(action?: string | null): { label: string; status: StatusType } {
  return (action && AUDIT_ACTION_META[action]) || { label: action ?? '', status: 'disabled' };
}
