/**
 * Hằng dùng chung cho cả hai màn Lưu kho (Thẻ kho `bin-card`, Thẻ kiểm kê `stock-card`).
 *
 * Trước đây các mã này viết thẳng ở từng nơi (`'DuThao'`, `'INTERNAL'`, `'IMPORT'`, `'BRANCH'`, độ rộng dialog…) —
 * đổi một mã là phải tìm khắp hai màn. Giá trị khớp BE: `AppConstants.ApprovalStatus` / `SignSubmitMode` /
 * `Direction` ở `inventory-service` và `WAREHOUSE.WH_LEVEL`.
 */

/** Trạng thái luồng duyệt (`STOCK_CARD.APPROVAL_STATUS`). */
export const APPROVAL_STATUS = {
  DRAFT: 'DuThao',
  PENDING: 'ChoDuyet',
  APPROVED: 'DaDuyet',
  REJECTED: 'TuChoi',
  CANCELLED: 'DaHuy',
} as const;

/** Hình thức trình ký (`STOCK_CARD.SIGN_SUBMIT_MODE`). */
export const SIGN_SUBMIT_MODE = {
  INTERNAL: 'INTERNAL',
  EXTERNAL: 'EXTERNAL',
} as const;

/** Loại phiếu của Thẻ kho (`STOCK_CARD.VOUCHER_DIRECTION`). */
export const VOUCHER_DIRECTION = {
  IMPORT: 'IMPORT',
  EXPORT: 'EXPORT',
} as const;

/** Cấp node trong cây kho (`WAREHOUSE.WH_LEVEL`) ứng với từng ô của form. */
export const WAREHOUSE_LEVEL = {
  BRANCH: 'BRANCH',
  SITE: 'SITE',
  BUILDING: 'BUILDING',
  COMPARTMENT: 'COMPARTMENT',
  LOT: 'LOT',
} as const;

/** Độ rộng các dialog của luồng duyệt và xem văn bản. */
export const STORAGE_DIALOG_WIDTH = {
  SUBMIT: '520px',
  APPROVE: '420px',
  REJECT: '520px',
  BIN_CARD_PRINT: '1040px',
  STOCK_CARD_PRINT: '960px',
} as const;
