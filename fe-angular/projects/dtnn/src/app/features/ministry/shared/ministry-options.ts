import type { TreeNode } from 'primeng/api';
import type { MinistryOption, MinistryWarehouseOption } from './ministry-catalog.dto';

export interface SelectOption<T> {
  value: T;
  label: string;
  uom?: string | null;
}

/**
 * `Mã — Tên`; thiếu một vế thì chỉ hiện vế còn lại. Tên đã là nhãn `Mã — Tên` (BE dựng sẵn) thì giữ nguyên,
 * khỏi ghép thành "Mã — Mã — Tên".
 */
export const codeName = (code: string | null | undefined, name: string | null | undefined): string => {
  const c = (code ?? '').trim();
  const n = (name ?? '').trim();
  if (n.includes(' — ')) {
    return n;
  }
  return c && n ? `${c} — ${n}` : c || n;
};

export const toCodeOptions = (rows: MinistryOption[]): SelectOption<string>[] =>
  rows.map((r) => ({ value: r.code, label: r.label }));

export const toIdOptions = (rows: MinistryOption[]): SelectOption<number>[] =>
  rows.filter((r) => r.id !== null).map((r) => ({ value: r.id as number, label: r.label, uom: r.uom }));

export const toWarehouseOptions = (rows: MinistryWarehouseOption[]): SelectOption<number>[] =>
  rows.map((r) => ({ value: r.value, label: codeName(r.code, r.label) }));

/**
 * Cây kho cho `cmm-treeselect`: mọi nút chọn được (md — "chọn được nút ở mọi cấp"). `key` là id kho.
 * Nút không có cha trong danh sách (hoặc BE chưa trả `parentId`) nằm ở cấp gốc.
 */
export const buildWarehouseTree = (rows: MinistryWarehouseOption[]): TreeNode<number>[] => {
  const nodes = new Map<number, TreeNode<number>>();
  for (const r of rows) {
    nodes.set(r.value, { key: String(r.value), label: codeName(r.code, r.label), data: r.value, children: [] });
  }
  const roots: TreeNode<number>[] = [];
  for (const r of rows) {
    const node = nodes.get(r.value) as TreeNode<number>;
    const parent = r.parentId == null || r.parentId === r.value ? undefined : nodes.get(r.parentId);
    if (parent) {
      parent.children = [...(parent.children ?? []), node];
    } else {
      roots.push(node);
    }
  }
  return roots;
};

/** Tìm nút theo id kho — để chọn lại kho đã lưu khi mở Sửa / Xem. */
export const findWarehouseNode = (tree: TreeNode<number>[], id: number | null): TreeNode<number> | null => {
  if (id === null) {
    return null;
  }
  for (const node of tree) {
    if (node.data === id) {
      return node;
    }
    const inChild = findWarehouseNode(node.children ?? [], id);
    if (inChild) {
      return inChild;
    }
  }
  return null;
};
