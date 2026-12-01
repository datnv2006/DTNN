export type PermissionWarehouseLevel = 'DEPT' | 'BRANCH' | 'SITE' | 'BUILDING';

export interface PermissionWarehouseNode {
  id: number;
  code: string;
  name: string;
  whLevel: PermissionWarehouseLevel;
  parentId: number | null;
  status: number;
  assignedCount: number;
  children: PermissionWarehouseNode[];
}

export interface WarehousePermissionUser {
  userId: string;
  employeeCode: string | null;
  username: string;
  fullName: string | null;
  orgUnitName: string | null;
  positionName: string | null;
  active: boolean;
}

export interface WarehouseAssignment {
  id: number;
  userId: string;
  warehouseId: number;
  user: WarehousePermissionUser;
  canView: boolean;
  canEdit: boolean;
  status: number;
  createdBy: string | null;
  createdAt: string | null;
  updatedBy: string | null;
  updatedAt: string | null;
}

export interface WarehousePermissionSource {
  permissionId: number;
  warehouseId: number;
  warehouseName: string;
  warehouseCode: string;
  canView: boolean;
  canEdit: boolean;
  inherited: boolean;
}

export interface EffectiveWarehousePermission {
  userId: string;
  user: WarehousePermissionUser;
  canView: boolean;
  canEdit: boolean;
  sources: WarehousePermissionSource[];
}

export interface WarehousePermissionPanel {
  direct: WarehouseAssignment[];
  effective: EffectiveWarehousePermission[];
}

export interface WarehousePermissionUpdate {
  canView: boolean;
  canEdit: boolean;
  status: number;
}

export interface WarehousePermissionUserPage {
  content: WarehousePermissionUser[];
  totalElements: number;
  page: number;
  size: number;
}

export interface PermissionTreeRow {
  node: PermissionWarehouseNode;
  depth: number;
  path: string;
  usable: boolean;
}
