import type { TreeNode } from 'primeng/api';
import type { WarehouseTreeNode } from '../../shared/services/quality-option.service';
import { WH_LEVEL } from '../../shared/utils/warehouse-tree.util';

/** Dữ liệu gắn vào mỗi nút của cây "Đơn vị / vị trí lưu kho". */
export interface LocationNodeData {
  id: number;
  level: string;
}

export type LocationNode = TreeNode<LocationNodeData>;

/** Các cấp hiện trên cây — đặc tả: Chi cục → Điểm kho → Nhà kho → Ngăn/Lô. */
const VISIBLE_LEVELS: ReadonlySet<string> = new Set([
  WH_LEVEL.BRANCH,
  WH_LEVEL.SITE,
  WH_LEVEL.BUILDING,
  WH_LEVEL.COMPARTMENT,
  WH_LEVEL.LOT,
]);

/**
 * Nút được CHỌN: Lô, hoặc Ngăn chưa chia lô (đặc tả So-bao-quan.md 01/10: "Bắt buộc chọn tới nút
 * Ngăn/Lô"). Ngăn đã chia lô thì phải chọn tiếp tới Lô — sổ gắn đúng một nút lá trong cây kho.
 */
function isSelectableLeaf(node: WarehouseTreeNode): boolean {
  if (node.whLevel === WH_LEVEL.LOT) {
    return true;
  }
  return (
    node.whLevel === WH_LEVEL.COMPARTMENT && !(node.children ?? []).some((child) => child.whLevel === WH_LEVEL.LOT)
  );
}

function toLocationNode(node: WarehouseTreeNode): LocationNode {
  const children = (node.children ?? []).filter((child) => VISIBLE_LEVELS.has(child.whLevel)).map(toLocationNode);
  const selectable = isSelectableLeaf(node);
  return {
    key: String(node.id),
    label: node.name,
    data: { id: node.id, level: node.whLevel },
    children,
    leaf: children.length === 0,
    // Nút cha không chọn được — bấm vào thì bung con (xem component, `toggleParentOnClick`).
    selectable,
    styleClass: selectable ? undefined : 'preservation-location-group',
  };
}

/**
 * Dựng cây chọn vị trí từ cây kho. Gốc API là cấp Cục (`DEPT`) — bỏ qua để cây bắt đầu từ Chi cục
 * như đặc tả.
 */
export function buildLocationTree(roots: WarehouseTreeNode[] | null | undefined): LocationNode[] {
  const branches: WarehouseTreeNode[] = [];
  const collect = (node: WarehouseTreeNode): void => {
    if (VISIBLE_LEVELS.has(node.whLevel)) {
      branches.push(node);
      return;
    }
    for (const child of node.children ?? []) {
      collect(child);
    }
  };
  for (const root of roots ?? []) {
    collect(root);
  }
  return branches.map(toLocationNode);
}

/** Tìm nút theo id kho — để hiện lại vị trí đã lưu khi mở sổ cũ. */
export function findLocationNode(nodes: LocationNode[], id: number | null | undefined): LocationNode | null {
  if (id == null) {
    return null;
  }
  for (const node of nodes) {
    if (node.data?.id === id) {
      return node;
    }
    const found = findLocationNode(node.children ?? [], id);
    if (found) {
      return found;
    }
  }
  return null;
}

/**
 * Mở sẵn các nút cha của nút đang chọn — mở dropdown là thấy ngay vị trí đã chọn, không phải bung
 * tay từng cấp.
 */
export function expandPathTo(nodes: LocationNode[], id: number | null | undefined): boolean {
  if (id == null) {
    return false;
  }
  for (const node of nodes) {
    if (node.data?.id === id) {
      return true;
    }
    if (expandPathTo(node.children ?? [], id)) {
      node.expanded = true;
      return true;
    }
  }
  return false;
}

/**
 * Chuỗi hiển thị của ô "Đơn vị / vị trí lưu kho" khi đã chọn: "Điểm kho / Nhà kho / Ngăn / Lô" (So-bao-quan.md dòng 95;
 * tester TC_QLCL_STDBQ_0127 — trước đây ô chỉ hiện tên Lô). Bỏ cấp Chi cục; nút không có trên cây thì trả chuỗi rỗng.
 */
export function locationPath(nodes: LocationNode[], id: number | null | undefined): string {
  if (id == null) {
    return '';
  }
  const path = pathTo(nodes, id) ?? [];
  return path
    .filter((node) => node.data?.level !== WH_LEVEL.BRANCH)
    .map((node) => (node.label ?? '').trim())
    .filter((label) => !!label)
    .join(' / ');
}

function pathTo(nodes: LocationNode[], id: number): LocationNode[] | null {
  for (const node of nodes) {
    if (node.data?.id === id) {
      return [node];
    }
    const sub = pathTo(node.children ?? [], id);
    if (sub) {
      return [node, ...sub];
    }
  }
  return null;
}
