import type { OpeningStockFilter } from '../dto/ministry-opening-stock.dto';

export const MINISTRY_OPENING_STOCK_REQUEST_ID = {
  SEARCH: 'ministryOpeningStock.search',
  EXPORT: 'ministryOpeningStock.export',
  TEMPLATE: 'ministryOpeningStock.template',
  IMPORT: 'ministryOpeningStock.import',
  PARAMS: 'ministryOpeningStock.params',
  BY_ID: 'ministryOpeningStock.byId',
  CREATE: 'ministryOpeningStock.create',
  UPDATE: 'ministryOpeningStock.update',
  DELETE: 'ministryOpeningStock.delete',
  WAREHOUSE_TREE: 'ministryOpeningStock.warehouseTree',
  GOODS_CATEGORIES: 'ministryOpeningStock.goodsCategories',
  GOODS: 'ministryOpeningStock.goods',
  WAREHOUSES: 'ministryOpeningStock.warehouses',
  ATTACHMENTS: 'ministryOpeningStock.attachments',
  UPLOAD_ATTACHMENT: 'ministryOpeningStock.uploadAttachment',
  DELETE_ATTACHMENT: 'ministryOpeningStock.deleteAttachment',
} as const;

export const MINISTRY_OPENING_STOCK_DEFAULT_PAGE_SIZE = 10;
/** Ô tìm nhanh "gõ tới đâu lọc tới đó": chờ người dùng ngừng gõ chừng này (ms) rồi mới gọi API, tránh gọi mỗi phím. */
export const MINISTRY_OPENING_STOCK_QUICK_SEARCH_DEBOUNCE_MS = 300;
/** Số bản ghi/trang — chốt chung của dự án: chỉ 10 / 20 / 50. */
export const MINISTRY_OPENING_STOCK_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/** Bộ lọc rỗng; Bộ/Ngành được facade gán Bộ mặc định (Bộ đầu danh sách) khi áp dụng. */
export const MINISTRY_OPENING_STOCK_EMPTY_FILTER: OpeningStockFilter = {
  keyword: '',
  ministryId: null,
  warehouseId: null,
  goodsCategoryId: null,
  goodsId: null,
  openingDateFrom: '',
  openingDateTo: '',
};

/**
 * Thứ tự Bộ/Ngành trong combobox — theo màn mẫu; Bộ đứng đầu là Bộ mặc định khi mở màn. Bộ không có trong danh sách
 * này xếp sau, theo mã.
 */
export const MINISTRY_OPENING_STOCK_MINISTRY_ORDER: readonly string[] = ['BQP', 'BCA', 'BCT', 'BNNPTNT', 'BYT'];

/** Số tồn kho / Đơn giá: số nguyên 1 – 99.999.999 (tối đa 8 chữ số) — khớp `OpeningStockServiceImpl`. */
export const MINISTRY_OPENING_STOCK_MAX_AMOUNT = 99_999_999;
export const MINISTRY_OPENING_STOCK_NOTE_MAX_LENGTH = 1000;
/** Mặc định của tham số N / M khi BE thiếu cấu hình (BA 26/10). */
export const MINISTRY_OPENING_STOCK_DEFAULT_DAYS = 7;

/** `DOCUMENT_LINK` của khối File đính kèm. */
export const MINISTRY_OPENING_STOCK_OBJECT_TYPE = 'OPENING_STOCK';
export const MINISTRY_OPENING_STOCK_LINK_ROLE = 'ATTACHMENT';
export const MINISTRY_OPENING_STOCK_ATTACHMENT_DESC_MAX_LENGTH = 255;
export const MINISTRY_OPENING_STOCK_ATTACHMENT_ACCEPT = '.pdf,.doc,.docx,.xls,.xlsx,.png,.jpg,.jpeg';

export const MINISTRY_OPENING_STOCK_EXPORT_FILE_NAME = 'danh-sach-ton-kho-ban-dau-bo-nganh.xlsx';
export const MINISTRY_OPENING_STOCK_TEMPLATE_FILE_NAME = 'bn-ton-kho_mau.xlsx';
/** Dung lượng tối đa của file nhập (MB) — quy tắc chung của BA. */
export const MINISTRY_OPENING_STOCK_IMPORT_MAX_SIZE_MB = 20;
