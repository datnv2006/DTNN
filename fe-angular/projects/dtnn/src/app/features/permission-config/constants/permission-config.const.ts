import type { StatusType } from '@cdtnn-core/ui';
import type { PermissionStatus, SubjectType } from '../dto/permission-rule.dto';

/**
 * Khoá phân biệt request cho LoadingService
 */
export const PERMISSION_CONFIG_REQUEST_ID = {
  // Rule
  RULE_SEARCH: 'PERMISSION_RULE_SEARCH',
  RULE_CREATE: 'PERMISSION_RULE_CREATE',
  RULE_UPDATE: 'PERMISSION_RULE_UPDATE',
  RULE_DELETE: 'PERMISSION_RULE_DELETE',
  RULE_TOGGLE: 'PERMISSION_RULE_TOGGLE',
  RULE_ENTITIES: 'PERMISSION_RULE_ENTITIES',
  RULE_COLUMNS: 'PERMISSION_RULE_COLUMNS',

  // Assignment
  ASSIGNMENT_SEARCH: 'PERMISSION_ASSIGNMENT_SEARCH',
  ASSIGNMENT_CREATE: 'PERMISSION_ASSIGNMENT_CREATE',
  ASSIGNMENT_UPDATE: 'PERMISSION_ASSIGNMENT_UPDATE',
  ASSIGNMENT_DELETE: 'PERMISSION_ASSIGNMENT_DELETE',
  ASSIGNMENT_TOGGLE: 'PERMISSION_ASSIGNMENT_TOGGLE',
  ASSIGNMENT_GROUPS: 'PERMISSION_ASSIGNMENT_GROUPS',
  ASSIGNMENT_USERS: 'PERMISSION_ASSIGNMENT_USERS',
  ASSIGNMENT_RULES: 'PERMISSION_ASSIGNMENT_RULES',
} as const;

/**
 * Trạng thái quy tắc/gán quyền
 */
export const PERMISSION_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

/**
 * Mặc định page size
 */
export const PERMISSION_CONFIG_DEFAULT_PAGE_SIZE = 10;

/**
 * Options cho dropdown page size
 */
export const PERMISSION_CONFIG_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/**
 * Mặc định sắp xếp rule
 */
export const PERMISSION_RULE_DEFAULT_SORT = { sortField: 'entityName', sortDirection: 'ASC' } as const;

/**
 * Mặc định sắp xếp assignment
 */
export const PERMISSION_ASSIGNMENT_DEFAULT_SORT = { sortField: 'priority', sortDirection: 'ASC' } as const;

/**
 * Options cho dropdown trạng thái — dùng làm bảng tra nhãn i18n theo value trả về từ AP_DOMAIN,
 * và làm danh sách dự phòng khi gọi AP_DOMAIN lỗi hoặc chưa seed COMMON_STATUS.
 */
export const PERMISSION_STATUS_OPTIONS: { label: string; value: PermissionStatus }[] = [
  { label: 'common.active', value: PERMISSION_STATUS.ACTIVE },
  { label: 'common.inactive', value: PERMISSION_STATUS.INACTIVE },
];

/** AP_DOMAIN TYPE chứa trạng thái hiệu lực dùng chung (seed COMMON_STATUS). */
export const PERMISSION_STATUS_DOMAIN_TYPE = 'COMMON_STATUS';

/**
 * Metadata cho trạng thái
 */
export const PERMISSION_STATUS_META: Record<PermissionStatus, { label: string; status: StatusType }> = {
  [PERMISSION_STATUS.ACTIVE]: { label: 'common.active', status: 'active' },
  [PERMISSION_STATUS.INACTIVE]: { label: 'common.inactive', status: 'disabled' },
};

/** AP_DOMAIN TYPE chứa loại đối tượng gán quyền (nhãn + mô tả + bật/tắt; BE kiểm cùng nguồn). */
export const SUBJECT_TYPE_DOMAIN_TYPE = 'DP_SUBJECT_TYPE';

/**
 * Icons cho loại gán quyền
 */
export const SUBJECT_TYPE_ICONS: Record<SubjectType, string> = {
  GLOBAL: 'pi pi-globe',
  GROUP: 'pi pi-users',
  USER: 'pi pi-user',
};

/**
 * AP_DOMAIN TYPE chứa toán tử điều kiện (VALUE = ký hiệu trong RULE_JSON; BE kiểm cùng nguồn).
 * Gồm cả inPermittedWarehouseTree, inUserScope (giá trị TÊN_VIEW.CỘT, view có cột USER_ID).
 */
export const RULE_OPERATOR_DOMAIN_TYPE = 'DP_RULE_OPERATOR';

/** AP_DOMAIN TYPE: toán tử không nhập giá trị (FE ẩn ô Giá trị) — isNull, isNotNull, inPermittedWarehouse(Tree). */
export const NO_VALUE_OPERATOR_DOMAIN_TYPE = 'DP_RULE_OPERATOR_NO_VALUE';

/** AP_DOMAIN TYPE: toán tử dùng được cho cột DATE/TIMESTAMP (BE chỉ nhận phần giao với tập compiler hỗ trợ). */
export const DATE_OPERATOR_DOMAIN_TYPE = 'DP_RULE_OPERATOR_DATE';

/** AP_DOMAIN TYPE: kết hợp điều kiện VÀ/HOẶC (VALUE = and/or). */
export const COMBINATOR_DOMAIN_TYPE = 'DP_RULE_COMBINATOR';
