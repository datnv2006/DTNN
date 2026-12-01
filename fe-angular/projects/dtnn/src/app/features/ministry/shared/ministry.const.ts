import type { MinistryDirection } from './ministry-catalog.dto';
import type { MinistryFilter } from './ministry.dto';

/** Theo khuôn `ap-domain` (hanx chốt 28/10): mặc định 10, tuỳ chọn 10 / 20 / 50 — cố ý lệch Rule §11.6. */
export const MINISTRY_DEFAULT_PAGE_SIZE = 10;
export const MINISTRY_PAGE_SIZE_OPTIONS = [10, 20, 50].map((n) => ({ value: n, label: String(n) }));

/** Rule §11.6 — sort mặc định gửi server; BE tự thêm khoá phụ theo id. */
export const MINISTRY_DEFAULT_SORTS = [{ field: 'createdAt', direction: 'DESC' }];

/** Ô tìm nhanh: tìm theo tên Bộ / danh mục / tên hàng / kho — đủ cho một cụm từ, không phải độ dài Ghi chú. */
export const MINISTRY_KEYWORD_MAX_LENGTH = 100;
/** Ghi chú: textarea ≤ 1000 (md). */
export const MINISTRY_NOTE_MAX_LENGTH = 1000;
/** Cột Nội dung của bảng File đính kèm: `DOCUMENT.DESCRIPTION` ≤ 500. */
export const MINISTRY_FILE_CONTENT_MAX_LENGTH = 500;
/** Số lượng / Đơn giá: tối đa 8 chữ số (md). */
export const MINISTRY_NUMBER_MAX = 99_999_999;

export const MINISTRY_ATTACHMENT_EXTENSIONS = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'png', 'jpg', 'jpeg'];
export const MINISTRY_ATTACHMENT_ACCEPT = MINISTRY_ATTACHMENT_EXTENSIONS.map((e) => `.${e}`).join(',');
/** 20MB / tệp đính kèm, cả Nhập lẫn Xuất. */
export const MINISTRY_ATTACHMENT_MAX_BYTES = 20 * 1024 * 1024;
/** File Excel "Nhập từ file". */
export const MINISTRY_IMPORT_MAX_BYTES = 10 * 1024 * 1024;
export const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

/** Bộ lọc rỗng — `ministryCode` do facade đặt về Bộ mặc định. */
export const MINISTRY_EMPTY_FILTER: MinistryFilter = {
  keyword: '',
  ministryCode: null,
  method: null,
  goodsCategoryId: null,
  goodsId: null,
  warehouseId: null,
  dateFrom: null,
  dateTo: null,
};

/** Khác biệt giữa 2 màn — mọi chuỗi hiển thị đi theo `i18n` (nhánh `ministryImport` / `ministryExport`). */
export interface MinistryScreenConfig {
  direction: MinistryDirection;
  /** Tiền tố i18n: `ministryImport` | `ministryExport`. */
  i18n: string;
  /** `DOCUMENT.DOCUMENT_TYPE` khi tải tệp đính kèm lên. */
  documentType: string;
  exportFileName: string;
  templateFileName: string;
  resultFileName: string;
}
