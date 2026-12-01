import type { GoodsCategoryTreeNode, GoodsTreeNode } from '../../../category/goods/dto/goods.dto';

/**
 * Node cây Loại hàng → Tên hàng của màn Yêu cầu về nhà kho (md 12/10: "Lấy từ Danh mục hàng DTQG, chỉ bản ghi Hiệu lực:
 * gốc = Loại hàng, các cấp con = Tên hàng (đa cấp)").
 *
 * Dựng từ `GET /category/api/goods/tree` rồi lọc/lật phẳng ở FE: cây chỉ vài trăm node nên không cần endpoint riêng.
 */
export interface GoodsFilterNode {
  /** `C:<id>` (loại hàng) | `G:<id>` (tên hàng) — loại hàng và mặt hàng có thể trùng id nên không dùng id trần làm khoá. */
  key: string;
  kind: 'category' | 'goods';
  id: number;
  /** Mã hàng DTQG (tên hàng) hoặc mã loại hàng. */
  code: string;
  name: string;
  /** Loại hàng gốc của node (chính nó nếu là loại hàng) — để form khoá Loại hàng theo node. */
  categoryId: number;
  categoryName: string;
  children: GoodsFilterNode[];
}

/** Hiệu lực = khác 0: `status` rỗng ở dữ liệu cũ vẫn tính là còn dùng, giống cây của màn Danh mục hàng hoá. */
const isActive = (status?: number | null): boolean => status !== 0;

const toGoodsNode = (goods: GoodsTreeNode, category: GoodsCategoryTreeNode): GoodsFilterNode => ({
  key: `G:${goods.id}`,
  kind: 'goods',
  id: goods.id,
  code: goods.code ?? '',
  name: goods.name ?? '',
  categoryId: category.id,
  categoryName: category.name ?? '',
  children: (goods.children ?? [])
    .filter((child) => isActive(child.status))
    .map((child) => toGoodsNode(child, category)),
});

/** Cây hiển thị: bỏ loại hàng/tên hàng ngừng dùng cùng toàn bộ nhánh con của chúng. */
export const buildGoodsFilterTree = (categories: GoodsCategoryTreeNode[] | null | undefined): GoodsFilterNode[] =>
  (categories ?? [])
    .filter((category) => isActive(category.status))
    .map((category) => ({
      key: `C:${category.id}`,
      kind: 'category' as const,
      id: category.id,
      code: category.code ?? '',
      name: category.name ?? '',
      categoryId: category.id,
      categoryName: category.name ?? '',
      children: (category.goodsList ?? [])
        .filter((goods) => isActive(goods.status))
        .map((goods) => toGoodsNode(goods, category)),
    }));

/** Tên hàng CẤP CUỐI (lá): chỉ loại này mới gắn được bộ chỉ tiêu — loại hàng không bao giờ là lá. */
export const isLeafGoods = (node: GoodsFilterNode | null | undefined): boolean =>
  !!node && node.kind === 'goods' && node.children.length === 0;

/**
 * Id các tên hàng cấp cuối nằm dưới node (node lá = chính nó): node lá lọc đúng bộ của lá, node cha gộp mọi lá con.
 * Rỗng khi node không có hàng nào (loại hàng chưa khai hàng) — backend hiểu là "không có dòng nào".
 */
export const leafGoodsIds = (node: GoodsFilterNode | null | undefined): number[] => {
  if (!node) {
    return [];
  }
  if (isLeafGoods(node)) {
    return [node.id];
  }
  return node.children.flatMap((child) => leafGoodsIds(child));
};

/** Bỏ dấu + hoa thường để tìm "gần đúng, bỏ dấu" như md; `đ` không tách được bằng NFD nên đổi riêng. */
export const normalizeSearchText = (value?: string | null): string =>
  (value ?? '')
    .normalize('NFD')
    .replaceAll(/[\u0300-\u036f]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .toLowerCase()
    .trim();

export interface GoodsFilterResult {
  nodes: GoodsFilterNode[];
  /** Khoá các node phải mở: tổ tiên của node khớp (nhánh khớp tự mở). */
  expandedKeys: Set<string>;
}

/**
 * Lọc cây theo từ khoá: node hiện khi chính nó hoặc con/cháu khớp (theo tên HOẶC mã hàng, không dấu).
 *
 * Node khớp được giữ nguyên cả nhánh con để chọn tiếp xuống được; node chỉ có con/cháu khớp thì chỉ giữ các nhánh
 * dẫn tới chỗ khớp. Từ khoá trống trả nguyên cây và không mở nhánh nào (mặc định đóng).
 */
export const filterGoodsTree = (nodes: GoodsFilterNode[], keyword: string): GoodsFilterResult => {
  const needle = normalizeSearchText(keyword);
  const expandedKeys = new Set<string>();
  if (!needle) {
    return { nodes, expandedKeys };
  }
  const visit = (node: GoodsFilterNode): GoodsFilterNode | null => {
    const selfMatches =
      normalizeSearchText(node.name).includes(needle) || normalizeSearchText(node.code).includes(needle);
    if (selfMatches) {
      return node;
    }
    const keptChildren = node.children.map(visit).filter((child): child is GoodsFilterNode => child !== null);
    if (keptChildren.length === 0) {
      return null;
    }
    expandedKeys.add(node.key);
    return { ...node, children: keptChildren };
  };
  return { nodes: nodes.map(visit).filter((node): node is GoodsFilterNode => node !== null), expandedKeys };
};

/** Tìm node theo khoá trong cây (duyệt sâu); không thấy trả `null`. */
export const findGoodsNode = (nodes: GoodsFilterNode[], key: string | null | undefined): GoodsFilterNode | null => {
  if (!key) {
    return null;
  }
  for (const node of nodes) {
    if (node.key === key) {
      return node;
    }
    const inChild = findGoodsNode(node.children, key);
    if (inChild) {
      return inChild;
    }
  }
  return null;
};

/**
 * Khoá các node TỔ TIÊN của node đang chọn (gốc → cha trực tiếp), không gồm chính nó; không thấy trả rỗng. Cây được vẽ
 * lại (vd quay về danh sách sau khi Lưu) thì mở sẵn các nhánh này để node đang chọn vẫn hiện và còn tô.
 */
export const ancestorKeys = (nodes: GoodsFilterNode[], key: string | null | undefined): string[] => {
  if (!key) {
    return [];
  }
  for (const node of nodes) {
    if (node.key === key) {
      return [];
    }
    const below = ancestorKeys(node.children, key);
    if (below.length > 0 || findGoodsNode(node.children, key)) {
      return [node.key, ...below];
    }
  }
  return [];
};
