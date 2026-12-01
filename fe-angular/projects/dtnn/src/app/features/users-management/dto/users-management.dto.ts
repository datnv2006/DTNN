export interface KeycloakUser {
  id: string;
  username: string;
  fullName: string | null;
  email: string;
  enabled: boolean;
  positionId: number | null;
  positionName: string;
  orgUnitId: number | null;
  orgUnitName: string;
}

export interface KeycloakUserRequest {
  id?: string;
  username: string;
  password?: string;
  fullName: string;
  email: string;
  positionId: number;
  orgUnitId: number;
}

export interface UserSearchCriteria {
  keyword?: string | null;
  username?: string | null;
  email?: string | null;
}

export interface UserSearchParams extends UserSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface UserPageResponse {
  content: KeycloakUser[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

export interface PositionOption {
  positionId: number;
  code?: string;
  name: string;
  /** Đơn vị có chức vụ này; null = dùng chung mọi đơn vị. */
  orgUnitId: number | null;
}

/** Một dòng `SYNC_ORG_UNIT` còn hiệu lực — FE dựng cây theo `parentId`. */
export interface OrgUnitOption {
  orgUnitId: number;
  code?: string;
  name: string;
  parentId: number | null;
  orgLevel?: string | null;
}

export type UserDialogMode = 'add' | 'edit' | 'view';

export interface UserFormDialogData {
  mode: UserDialogMode;
  editData?: KeycloakUser;
}
