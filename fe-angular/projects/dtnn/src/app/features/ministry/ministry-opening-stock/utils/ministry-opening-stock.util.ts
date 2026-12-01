import type { TreeNode } from 'primeng/api';
import type { OpeningStockDto, OpeningStockOption, OpeningStockWarehouseNode } from '../dto/ministry-opening-stock.dto';

/** Chuỗi rỗng ⇒ `null` (gửi BE), đồng thời bỏ khoảng trắng đầu/cuối. */
export const trimToNull = (value?: string | null): string | null => {
  const cleaned = (value ?? '').trim();
  return cleaned.length ? cleaned : null;
};

/** Bộ/Ngành = các nút gốc của cây kho (không cha, không có cấp kho — `WH_LEVEL` NULL). */
export const toMinistryOptions = (roots: OpeningStockWarehouseNode[]): OpeningStockOption[] =>
  roots
    .filter((node) => node.parentId == null && !node.whLevel)
    .map((node) => ({ value: node.id, label: `${node.code} — ${node.name}`, code: node.code }));

/**
 * Kho dự trữ thuộc Bộ `ministryId` (mọi cấp, kể cả nút gốc — khớp file mẫu nhập); bỏ trống ⇒ kho của mọi Bộ.
 * Dùng cho combobox phẳng ở vùng Lọc nâng cao.
 */
export const toWarehouseOptions = (
  roots: OpeningStockWarehouseNode[],
  ministryId?: number | null,
): OpeningStockOption[] => {
  const options: OpeningStockOption[] = [];
  const walk = (node: OpeningStockWarehouseNode): void => {
    options.push({ value: node.id, label: `${node.code} — ${node.name}`, code: node.code });
    for (const child of node.children ?? []) {
      walk(child);
    }
  };
  for (const root of roots) {
    if (ministryId == null || root.id === ministryId) {
      walk(root);
    }
  }
  return options;
};

/** Nhánh Kho dự trữ của Bộ `ministryId` dạng `TreeNode` cho ô chọn cây — `key` = id kho, chọn được ở mọi cấp. */
export const toWarehouseTreeNodes = (roots: OpeningStockWarehouseNode[], ministryId?: number | null): TreeNode[] => {
  const toNode = (node: OpeningStockWarehouseNode): TreeNode => ({
    key: String(node.id),
    label: `${node.code} — ${node.name}`,
    data: node.id,
    expanded: true,
    children: (node.children ?? []).map(toNode),
  });
  return roots.filter((root) => ministryId != null && root.id === ministryId).map(toNode);
};

/** Tìm nút theo id kho trong cây đã dựng bằng {@link toWarehouseTreeNodes}. */
export const findWarehouseTreeNode = (nodes: TreeNode[], id: number | null | undefined): TreeNode | null => {
  for (const node of nodes) {
    if (node.data === id) {
      return node;
    }
    const found = findWarehouseTreeNode(node.children ?? [], id);
    if (found) {
      return found;
    }
  }
  return null;
};

/** Ô lưới dạng `Mã — Tên`; thiếu tên thì chỉ hiện mã, thiếu cả hai thì `—`. */
export const toCodeNameLabel = (code?: string | null, name?: string | null): string => {
  const c = (code ?? '').trim();
  const n = (name ?? '').trim();
  if (c && n) {
    return `${c} — ${n}`;
  }
  return c || n || '—';
};

/** Gắn các nhãn hiển thị của lưới (Bộ, Danh mục, Tên hàng, Kho, Đơn vị tính). */
export const withDisplayLabels = (row: OpeningStockDto): OpeningStockDto => ({
  ...row,
  ministryLabel: toCodeNameLabel(row.ministryCode, row.ministryName),
  goodsCategoryLabel: toCodeNameLabel(row.goodsCategoryCode, row.goodsCategoryName),
  goodsLabel: toCodeNameLabel(row.goodsCode, row.goodsName),
  warehouseLabel: toCodeNameLabel(row.warehouseCode, row.warehouseName),
  uomLabel: row.uomName?.trim() || row.uom?.trim() || '—',
});

/**
 * Bảo đảm giá trị ĐANG CHỌN của bản ghi có mặt trong danh sách lựa chọn. API catalog lọc theo Bộ có thể không trả
 * đúng danh mục / hàng của bản ghi (vd dữ liệu chưa ánh xạ vào Bộ); thiếu thì ô chọn rơi về placeholder dù bản ghi
 * vẫn có giá trị — nên thêm nó vào đầu danh sách, nhãn `Mã — Tên` lấy từ chính bản ghi.
 */
export const withCurrentOption = (
  options: OpeningStockOption[],
  id: number | null | undefined,
  code?: string | null,
  name?: string | null,
): OpeningStockOption[] => {
  if (id == null || options.some((option) => option.value === id)) {
    return options;
  }
  return [{ value: id, label: toCodeNameLabel(code, name), code: code?.trim() || undefined }, ...options];
};
