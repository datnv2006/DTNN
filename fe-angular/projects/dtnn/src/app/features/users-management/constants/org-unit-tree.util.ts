import type { TreeNode } from 'primeng/api';
import type { OrgUnitOption } from '../dto/users-management.dto';

export type OrgUnitNode = TreeNode<OrgUnitOption>;

/**
 * Dựng cây "Đơn vị" từ danh sách phẳng `SYNC_ORG_UNIT` (nối theo `parentId`).
 *
 * Giữ nguyên thứ tự backend trả về (mặc định chung: mới tạo lên đầu) cho cả gốc lẫn con.
 * Đơn vị có cha không nằm trong danh sách (cha hết hiệu lực / chưa đồng bộ) hoặc dính vòng cha–con
 * thì đưa lên làm gốc — để không đơn vị nào bị mất khỏi ô chọn.
 */
export function buildOrgUnitTree(rows: OrgUnitOption[] | null | undefined): OrgUnitNode[] {
  const list = rows ?? [];
  const byId = new Map<number, OrgUnitOption>(list.map((row) => [row.orgUnitId, row]));
  const nodes = new Map<number, OrgUnitNode>(
    list.map((row) => [row.orgUnitId, { key: String(row.orgUnitId), label: row.name, data: row, children: [], leaf: true }]),
  );
  const roots: OrgUnitNode[] = [];

  for (const row of list) {
    const node = nodes.get(row.orgUnitId) as OrgUnitNode;
    const parent = row.parentId == null || hasCycle(row, byId) ? undefined : nodes.get(row.parentId);
    if (parent) {
      parent.children?.push(node);
      parent.leaf = false;
    } else {
      roots.push(node);
    }
  }
  return roots;
}

/** Tìm nút theo `orgUnitId` (duyệt sâu). */
export function findOrgUnitNode(nodes: OrgUnitNode[], id: number | null | undefined): OrgUnitNode | null {
  if (id == null) {
    return null;
  }
  for (const node of nodes) {
    if (node.data?.orgUnitId === id) {
      return node;
    }
    const found = findOrgUnitNode(node.children ?? [], id);
    if (found) {
      return found;
    }
  }
  return null;
}

/** Mở sẵn các cấp cha của nút đang chọn, để mở ô chọn ra là thấy ngay đơn vị của user. */
export function expandOrgUnitPath(nodes: OrgUnitNode[], id: number | null | undefined): boolean {
  if (id == null) {
    return false;
  }
  for (const node of nodes) {
    if (node.data?.orgUnitId === id) {
      return true;
    }
    if (expandOrgUnitPath(node.children ?? [], id)) {
      node.expanded = true;
      return true;
    }
  }
  return false;
}

/**
 * Đi ngược lên các cấp cha; quay về CHÍNH nó mới là nằm trong vòng. Gặp một nút khác đã đi qua là vòng ở
 * PHÍA TRÊN (C → A, A ↔ B): C không thuộc vòng, vẫn gắn được dưới A (A lên gốc).
 */
function hasCycle(row: OrgUnitOption, byId: Map<number, OrgUnitOption>): boolean {
  const seen = new Set<number>([row.orgUnitId]);
  let parentId = row.parentId;
  while (parentId != null) {
    if (parentId === row.orgUnitId) {
      return true;
    }
    if (seen.has(parentId)) {
      return false;
    }
    seen.add(parentId);
    parentId = byId.get(parentId)?.parentId ?? null;
  }
  return false;
}
