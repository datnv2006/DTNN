export const STOCK_INVENTORY_REQUEST_ID = {
  SEARCH: 'STOCK_INVENTORY_SEARCH',
  SERIALS: 'STOCK_INVENTORY_SERIALS',
  EXPORT: 'STOCK_INVENTORY_EXPORT',
  WAREHOUSE_TREE: 'STOCK_INVENTORY_WAREHOUSE_TREE',
  GOODS_TREE: 'STOCK_INVENTORY_GOODS_TREE',
} as const;

export const STOCK_INVENTORY_DEFAULT_PAGE_SIZE = 10;

/** `tra-cuu-hang-ton-kho.md` §7.4 / §8.3: 10 / 20 / 50 (bỏ 5 — chốt 28/10), mặc định 10 — cả vùng E lẫn vùng F. */
export const STOCK_INVENTORY_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/** Sort mặc định ở server (Rule §11.6) — backend cố định `CREATED_AT DESC, ID DESC`, gửi kèm cho đúng hợp đồng. */
export const STOCK_INVENTORY_DEFAULT_SORTS = [
  { field: 'createdAt', direction: 'DESC' },
  { field: 'id', direction: 'DESC' },
] as const;

/** Tên file kết xuất (§4.2) — dự phòng khi header `Content-Disposition` không đọc được. */
export const STOCK_INVENTORY_EXPORT_FILE = 'tra_cuu_theo_hien_trang.xlsx';

/** Cấp cây kho (`WAREHOUSE.WH_LEVEL`) — màn chỉ hiện 5 cấp từ Chi cục (§6.1). */
export const WAREHOUSE_LEVEL = {
  BRANCH: 'BRANCH',
  SITE: 'SITE',
  BUILDING: 'BUILDING',
  COMPARTMENT: 'COMPARTMENT',
  LOT: 'LOT',
} as const;

/** "Mỗi cấp một biểu tượng riêng" (§6.1). */
export const WAREHOUSE_LEVEL_ICON: Record<string, string> = {
  BRANCH: 'pi pi-building',
  SITE: 'pi pi-map-marker',
  BUILDING: 'pi pi-home',
  COMPARTMENT: 'pi pi-th-large',
  LOT: 'pi pi-box',
};

/** Khoá node cây hàng: loại hàng và mặt hàng chung một cây nên phải tách tiền tố. */
export const GOODS_NODE_PREFIX = {
  CATEGORY: 'c',
  GOODS: 'g',
} as const;

/**
 * Có tick nhưng không node nào mang GOODS_ID (vd chỉ tick một Loại hàng chưa có mặt hàng): gửi ID không tồn tại
 * để ra kết quả rỗng — gửi mảng rỗng là backend hiểu "lấy toàn bộ" (BR7). GOODS_ID sinh từ sequence, bắt đầu từ 1.
 */
export const NO_MATCH_GOODS_ID = 0;
