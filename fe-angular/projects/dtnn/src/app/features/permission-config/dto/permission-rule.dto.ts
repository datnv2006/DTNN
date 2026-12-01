/** Trạng thái quy tắc/gán quyền */
export type PermissionStatus = 0 | 1;

/** Loại gán quyền */
export type SubjectType = 'GLOBAL' | 'USER' | 'GROUP';

/** Toán tử kết hợp điều kiện */
export type Combinator = 'and' | 'or';

/** Toán tử so sánh */
export type RuleOperator = '=' | '!=' | '>' | '<' | '>=' | '<=' | 'in' | 'notIn' | 'intree' | 'between' | 'contains' | 'startsWith' | 'endsWith' | 'beginsWith' | 'isNull' | 'isNotNull' | 'inPermittedWarehouse' | 'inPermittedWarehouseTree' | 'inUserScope';

/**
 * Node điều kiện trong query builder
 */
export interface RuleCondition {
  field: string;
  operator: RuleOperator;
  value: string | number | null;
  valueType?: 'fixed' | 'dynamic' | 'date'; // date = BE gắn khi cột DATE/TIMESTAMP, value dạng yyyy-MM-dd
}

/**
 * Nhóm điều kiện (hỗ trợ nested)
 */
export interface RuleGroup {
  combinator: Combinator;
  rules: Array<RuleCondition | RuleGroup>;
}

/**
 * JSON cấu trúc của rule
 */
export interface RuleJsonStructure extends RuleGroup { }

/**
 * DTO Quy tắc phân quyền dữ liệu
 */
export interface PermissionRule {
  id: number;
  entityName: string;
  ruleCode: string;
  ruleName: string;
  description?: string | null;
  ruleJson: string; // JSON string của RuleJsonStructure
  status: PermissionStatus;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
}

/**
 * Request tạo/sửa rule
 */
export interface PermissionRuleRequest {
  id?: number; // Required khi update, optional khi create
  entityName: string;
  ruleCode: string;
  ruleName: string;
  description?: string | null;
  ruleJson: string;
  status: PermissionStatus;
}

/**
 * Điều kiện tìm kiếm rule
 */
export interface PermissionRuleSearchCriteria {
  keyword?: string | null;
  entityName?: string | null;
  status?: PermissionStatus | null;
}

/**
 * Tham số tìm kiếm rule
 */
export interface PermissionRuleSearchParams extends PermissionRuleSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/**
 * Response phân trang rule
 */
export interface PermissionRulePageResponse {
  content: PermissionRule[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}

/**
 * Chế độ dialog rule
 */
export type PermissionRuleDialogMode = 'ADD' | 'EDIT';

/**
 * Dữ liệu dialog rule
 */
export interface PermissionRuleFormDialogData {
  mode: PermissionRuleDialogMode;
  editData?: PermissionRule;
}

/**
 * Metadata cột của bảng (để build query)
 */
export interface EntityColumnMetadata {
  field: string;
  label: string;
  type: 'NUMBER' | 'VARCHAR' | 'DATE' | 'TIMESTAMP';
}

/**
 * Option cho dropdown bảng
 */
export interface EntityTableOption {
  value: string;
  label: string;
}
