import type { StockCardApprovalStatus, StockCardOption } from '../dto/stock-card-common.dto';

export const STOCK_CARD_DEFAULT_PAGE_SIZE = 10;

/** 10/20/50/100 dòng mỗi trang; backend chặn cỡ trang khác. */
export const STOCK_CARD_PAGE_SIZE_OPTIONS: StockCardOption<number>[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/**
 * Sắp xếp mặc định — bản ghi mới nhất lên đầu.
 *
 * KHÔNG khai sort phá hòa ở FE: khóa chính mỗi bảng một tên (`criteriaSetId`, `bookId`,
 * `docHeaderId`, `documentId`…), gửi `id` lên thì Spring Data ném
 * `No property 'id' found for type ...`. Backend tự nối khóa chính của chính nó.
 */
export const STOCK_CARD_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' } as const;

/**
 * Trạng thái luồng duyệt hiển thị trên hàng tab của các màn chứng từ.
 *
 * 3 trạng thái Dự thảo/Chờ ký/Đã ký là đúng hàng tab prototype đang dùng
 * (`Quan-ly-kiem-tra-chat-luong/index.html:217-220`); 4 mã còn lại của `APPROVAL_STATUS` vẫn map
 * được nhãn để bảng không hiện mã trần khi dữ liệu đến từ luồng duyệt khác.
 */
export const STOCK_CARD_APPROVAL_STATUS_LABELS: Record<StockCardApprovalStatus, string> = {
  DuThao: 'Dự thảo',
  ChoKy: 'Chờ ký',
  DaKy: 'Đã ký',
  ChoDuyet: 'Chờ duyệt',
  DaDuyet: 'Đã duyệt',
  TuChoi: 'Từ chối',
  DaHuy: 'Đã hủy',
};

export function getStockCardApprovalStatusLabel(value?: string | null): string {
  if (!value) {
    return '';
  }
  return STOCK_CARD_APPROVAL_STATUS_LABELS[value as StockCardApprovalStatus] ?? value;
}
