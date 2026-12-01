import { TreeNode } from 'primeng/api';
import { ParamOptionRow } from '../dto/report-viewer.dto';
import { paramValueText } from './param-value-text';

/** Cột cha trong kết quả nguồn dữ liệu của ô TreeSelect (so không phân biệt hoa thường). */
export const PARENT_VALUE_COLUMN = 'PARENT_VALUE';

export interface ParamOptionTree {
  roots: TreeNode<ParamOptionRow>[];
  /** Tra nút theo giá trị (chuỗi) để hiện lại giá trị đang có trên form. */
  byKey: Map<string, TreeNode<ParamOptionRow>>;
}

const normalizedSearch = (value: string): string => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase().trim();

/** Keep matching descendants with their ancestors; matching a parent retains its whole subtree. */
export function filterParamOptionTree(nodes: TreeNode[], text: string): TreeNode[] {
  const query = normalizedSearch(text);
  if (!query) {
    return nodes;
  }
  return nodes.flatMap((node) => {
    if (normalizedSearch(node.label ?? '').includes(query)) {
      return [node];
    }
    const children = filterParamOptionTree(node.children ?? [], query);
    return children.length ? [{ ...node, children, expanded: true }] : [];
  });
}

const columnOf = (row: ParamOptionRow, name: string): string | undefined =>
  Object.keys(row).find((key) => key.toLowerCase() === name.toLowerCase());

const text = paramValueText;

/**
 * Dựng cây cho ô TreeSelect từ danh sách phẳng của nguồn dữ liệu: mỗi dòng là một nút (`valueKey` = khoá,
 * `labelKey` = nhãn), cột `PARENT_VALUE` trỏ tới giá trị của nút cha. Cha không có trong danh sách (hoặc rỗng) ⇒
 * nút gốc. Nhãn bỏ khoảng thụt đầu dòng — nguồn dạng cây thường LPAD tên để hiện được trong dropdown phẳng.
 */
export function buildParamOptionTree(rows: ParamOptionRow[], valueKey?: string | null, labelKey?: string | null): ParamOptionTree {
  const byKey = new Map<string, TreeNode<ParamOptionRow>>();
  if (!rows?.length) {
    return { roots: [], byKey };
  }
  const valueCol = (valueKey && columnOf(rows[0], valueKey)) || Object.keys(rows[0])[0];
  const labelCol = (labelKey && columnOf(rows[0], labelKey)) || valueCol;
  const parentCol = columnOf(rows[0], PARENT_VALUE_COLUMN);

  for (const row of rows) {
    const key = text(row[valueCol]);
    byKey.set(key, { key, label: text(row[labelCol]).replace(/^[\s ]+/, ''), data: row, children: [] });
  }
  const roots: TreeNode<ParamOptionRow>[] = [];
  for (const row of rows) {
    const node = byKey.get(text(row[valueCol]));
    const parent = parentCol ? byKey.get(text(row[parentCol])) : undefined;
    if (!node) {
      continue;
    }
    if (parent && parent !== node) {
      parent.children?.push(node);
    } else {
      roots.push(node);
    }
  }
  for (const node of byKey.values()) {
    node.leaf = !node.children?.length;
  }
  for (const root of roots) {
    root.expanded = true;
  }
  return { roots, byKey };
}
