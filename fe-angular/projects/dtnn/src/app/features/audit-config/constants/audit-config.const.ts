import type { StatusType } from '@cdtnn-core/ui';
import type { AuditFlag } from '../dto/audit-config.dto';

/** Khoá phân biệt request cho LoadingService (interceptor bật/tắt BlockUI theo khoá này).
 * @param SEARCH Khoá tìm kiếm.
 * @param CREATE Khoá tạo mới.
 * @param UPDATE Khoá cập nhật.
 * @param DELETE Khoá xoá.
 * @param TOGGLE Khoá bật/tắt.
 * @param TABLES Khoá tải danh sách bảng.
 * @param REFRESH_CACHE Khoá làm mới cache.
 * @param BULK_UPDATE Khoá bật/tắt nhiều bản ghi cùng lúc.
 */
export const AUDIT_CONFIG_REQUEST_ID = {
  SEARCH: 'AUDIT_CONFIG_SEARCH',
  CREATE: 'AUDIT_CONFIG_CREATE',
  UPDATE: 'AUDIT_CONFIG_UPDATE',
  DELETE: 'AUDIT_CONFIG_DELETE',
  TOGGLE: 'AUDIT_CONFIG_TOGGLE',
  TABLES: 'AUDIT_CONFIG_TABLES',
  REFRESH_CACHE: 'AUDIT_CONFIG_REFRESH_CACHE',
  BULK_UPDATE: 'AUDIT_CONFIG_BULK_UPDATE',
} as const;

/** Cờ Hiệu lực/Hết hiệu lực. 
 * @param YES Cờ Hiệu lực.
 * @param NO Cờ Hết hiệu lực.
*/
export const AUDIT_CONFIG_FLAG = {
  YES: 'Y' as AuditFlag,
  NO: 'N' as AuditFlag,
} as const;

/** Mặc định số lượng bản ghi trên một trang. */
export const AUDIT_CONFIG_DEFAULT_PAGE_SIZE = 10;

/** Options cho dropdown số lượng bản ghi trên một trang. */
export const AUDIT_CONFIG_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/** Mặc định sắp theo entityName tăng dần. */
export const AUDIT_CONFIG_DEFAULT_SORT = { sortField: 'entityName', sortDirection: 'ASC' } as const;

/** Options cho dropdown lọc cờ Hiệu lực/Hết hiệu lực.
 * @param YES Label cho cờ Hiệu lực.
 * @param NO Label cho cờ Hết hiệu lực.
 */
export const AUDIT_CONFIG_ENABLED_OPTIONS: { label: string; value: AuditFlag }[] = [
  { label: 'common.active', value: AUDIT_CONFIG_FLAG.YES },
  { label: 'common.inactive', value: AUDIT_CONFIG_FLAG.NO },
];

/** Nhãn + màu badge cho cờ Hiệu lực/Hết hiệu lực trong lưới. */
/**
 * @param Y Nhãn + màu badge cho cờ Hiệu lực.
 * @param N Nhãn + màu badge cho cờ Hết hiệu lực.
 */
export const AUDIT_CONFIG_FLAG_META: Record<AuditFlag, { label: string; status: StatusType }> = {
  Y: { label: 'common.active', status: 'active' },
  N: { label: 'common.inactive', status: 'disabled' },
};
