import type {
  PermissionTreeRow,
  PermissionWarehouseNode,
  WarehouseAssignment,
  WarehousePermissionUpdate,
} from './warehouse-permission.dto';

export const PERMISSION_LEVEL_LABELS = {
  DEPT: 'warehouse.level.dept',
  BRANCH: 'warehouse.level.branch',
  SITE: 'warehouse.level.site',
  BUILDING: 'warehouse.level.building',
} as const;
// Theo prototype: Cục = landmark, Chi cục = building, Điểm kho = map-marker, Nhà kho = warehouse.
export const PERMISSION_LEVEL_ICONS = {
  DEPT: 'pi-building-columns',
  BRANCH: 'pi-building',
  SITE: 'pi-map-marker',
  BUILDING: 'pi-warehouse',
} as const;

export function flattenPermissionTree(
  nodes: PermissionWarehouseNode[],
  path = '',
  depth = 0,
  usable = true,
): PermissionTreeRow[] {
  return nodes.flatMap((node) => {
    const current = {
      node,
      depth,
      path: path ? `${path} / ${node.name}` : node.name,
      usable: usable && node.status === 1,
    };
    return [current, ...flattenPermissionTree(node.children, current.path, depth + 1, current.usable)];
  });
}

export function permissionChange(
  row: WarehouseAssignment,
  field: 'canView' | 'canEdit' | 'status',
  value: boolean,
): WarehousePermissionUpdate {
  const update = { canView: row.canView, canEdit: row.canEdit, status: row.status };
  if (field === 'status') {
    update.status = value ? 1 : 0;
  } else {
    update[field] = value;
  }
  if (field === 'canEdit' && value) {
    update.canView = true;
  }
  if (field === 'canView' && !value) {
    update.canEdit = false;
  }
  return update;
}

/** Escape chữ trước khi ghép vào câu dịch hiển thị qua `[innerHTML]`. */
export function escapeHtml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}
