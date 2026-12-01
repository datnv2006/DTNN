import type { TreeNode } from 'primeng/api';
import type { GoodsCategoryTreeDto, GoodsTreeNodeDto, WarehouseTreeNodeDto } from '../dto/stock-inventory.dto';
import { GOODS_NODE_PREFIX, WAREHOUSE_LEVEL, WAREHOUSE_LEVEL_ICON } from './stock-inventory.const';

/**
 * Cây Danh mục kho 5 cấp (§6.1): gốc là **Chi cục**. Cấp trên Chi cục (Cục) nếu có thì bỏ qua và
 * đưa thẳng các Chi cục lên làm gốc.
 */
export const buildWarehouseTree = (roots: WarehouseTreeNodeDto[] | null | undefined): TreeNode<number>[] => {
  const branches: WarehouseTreeNodeDto[] = [];
  const collect = (nodes: WarehouseTreeNodeDto[]): void => {
    for (const node of nodes) {
      if (node.whLevel === WAREHOUSE_LEVEL.BRANCH) {
        branches.push(node);
      } else {
        collect(node.children ?? []);
      }
    }
  };
  collect(roots ?? []);
  return branches.map(toWarehouseNode);
};

const toWarehouseNode = (node: WarehouseTreeNodeDto): TreeNode<number> => {
  const children = (node.children ?? []).map(toWarehouseNode);
  return {
    key: String(node.id),
    data: node.id,
    label: node.code && node.whLevel === WAREHOUSE_LEVEL.SITE ? `${node.code} - ${node.name}` : node.name,
    icon: WAREHOUSE_LEVEL_ICON[node.whLevel] ?? 'pi pi-folder',
    children,
    leaf: children.length === 0,
  };
};

/** Cây hàng hóa 3 cấp (§5.1): Loại hàng → Tên hàng → Quy cách. `data` = GOODS_ID, `null` ở node Loại hàng. */
export const buildGoodsTree = (categories: GoodsCategoryTreeDto[] | null | undefined): TreeNode<number | null>[] =>
  (categories ?? []).map((category) => ({
    key: `${GOODS_NODE_PREFIX.CATEGORY}${category.id}`,
    data: null,
    label: category.name,
    children: (category.goodsList ?? []).map(toGoodsNode),
  }));

const toGoodsNode = (goods: GoodsTreeNodeDto): TreeNode<number | null> => ({
  key: `${GOODS_NODE_PREFIX.GOODS}${goods.id}`,
  data: goods.id,
  label: goods.name,
  children: (goods.children ?? []).map(toGoodsNode),
});

/** GOODS_ID của mọi node đã tick (node Loại hàng không mang ID — con của nó đã nằm trong selection). */
export const selectedGoodsIds = (selection: TreeNode<number | null>[] | null | undefined): number[] =>
  (selection ?? []).map((node) => node.data).filter((id): id is number => typeof id === 'number');

/** Đường dẫn đầy đủ của node — `Lương thực / Thóc tẻ / Thóc tẻ - Hạt ngắn`. */
export const nodePath = (node: TreeNode): string => {
  const parts: string[] = [];
  let current: TreeNode | undefined = node;
  while (current) {
    parts.unshift(current.label ?? '');
    current = current.parent;
  }
  return parts.join(' / ');
};

/**
 * Các node "đại diện" của lựa chọn (§5.4): nhánh tick trọn vẹn chỉ nêu node cha; nhánh tick lẻ nêu từng node con.
 * Đi từ gốc xuống, gặp node đã tick thì dừng (cả nhánh dưới đã nằm trong nó).
 */
export const representativeNodes = <T>(
  roots: TreeNode<T>[],
  selection: TreeNode<T>[] | null | undefined,
): TreeNode<T>[] => {
  const selectedKeys = new Set((selection ?? []).map((node) => node.key));
  const result: TreeNode<T>[] = [];
  const walk = (nodes: TreeNode<T>[]): void => {
    for (const node of nodes) {
      if (selectedKeys.has(node.key)) {
        result.push(node);
      } else {
        walk(node.children ?? []);
      }
    }
  };
  walk(roots);
  return result;
};

/** Nhãn ô chọn (§5.4): một mục → đường dẫn đầy đủ; nhiều mục → tên các node đại diện, phân tách dấu phẩy. */
export const goodsSelectionLabel = <T>(representatives: TreeNode<T>[]): string => {
  if (representatives.length === 1) {
    return nodePath(representatives[0]);
  }
  return representatives.map((node) => node.label ?? '').join(', ');
};

/** Tooltip (§5.4): đường dẫn đầy đủ từng mục, mỗi mục một dòng; rỗng khi chưa chọn. */
export const goodsSelectionTooltip = <T>(representatives: TreeNode<T>[]): string =>
  representatives.map(nodePath).join('\n');

/** Gắn `parent` cho mọi node để dựng đường dẫn (PrimeNG chỉ gắn khi người dùng thao tác). */
export const linkParents = <T>(nodes: TreeNode<T>[], parent?: TreeNode<T>): TreeNode<T>[] => {
  for (const node of nodes) {
    node.parent = parent;
    linkParents(node.children ?? [], node);
  }
  return nodes;
};
