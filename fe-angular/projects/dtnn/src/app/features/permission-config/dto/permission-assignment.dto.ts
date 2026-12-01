import type { PermissionStatus, SubjectType } from './permission-rule.dto';

/**
 * DTO Gán quyền dữ liệu
 */
export interface PermissionAssignment {
  id: number;
  subjectType: SubjectType;
  subjectId: string | null; // null cho GLOBAL, UUID cho USER, GROUP_ID string cho GROUP
  subjectName?: string; // Tên hiển thị (từ backend hoặc join)
  entityName: string;
  ruleId: number;
  ruleName?: string; // Tên rule (join từ rule table)
  ruleCode?: string; // Mã rule (join từ rule table)
  priority: number;
  status: PermissionStatus;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/**
 * Request tạo/sửa assignment
 */
export interface PermissionAssignmentRequest {
  id?: number; // Required khi update, optional khi create
  subjectType: SubjectType;
  subjectId: string | null;
  entityName: string;
  ruleId: number;
  priority: number;
  status: PermissionStatus;
}

/**
 * Điều kiện tìm kiếm assignment
 */
export interface PermissionAssignmentSearchCriteria {
  keyword?: string | null;
  subjectType?: SubjectType | null;
  entityName?: string | null;
  status?: PermissionStatus | null;
}

/**
 * Tham số tìm kiếm assignment
 */
export interface PermissionAssignmentSearchParams extends PermissionAssignmentSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/**
 * Response phân trang assignment
 */
export interface PermissionAssignmentPageResponse {
  content: PermissionAssignment[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}

/**
 * Chế độ dialog assignment
 */
export type PermissionAssignmentDialogMode = 'ADD' | 'EDIT';

/**
 * Dữ liệu dialog assignment
 */
export interface PermissionAssignmentFormDialogData {
  mode: PermissionAssignmentDialogMode;
  editData?: PermissionAssignment;
}

/**
 * Option cho dropdown GROUP
 */
export interface GroupOption {
  id: number;
  code: string;
  name: string;
  parentId: number | null;
  level?: number; // Để hiển thị indent trong tree
}

/**
 * Option cho dropdown USER
 */
export interface UserOption {
  id: string; // UUID Keycloak
  username: string;
  fullName: string;
  email?: string;
}

/**
 * Option cho dropdown RULE (filter theo entity)
 */
export interface RuleOption {
  id: number;
  ruleCode: string;
  ruleName: string;
  entityName: string;
}
