/**
 * Kiểu dùng chung cho màn **Sổ theo dõi thẻ kho** — bản clone riêng của `stock-card`, tách khỏi
 * `features/quality/shared/dto/quality-common.dto.ts` để không phụ thuộc chéo sang phân hệ Quản lý
 * chất lượng hàng.
 */

/** Một dòng dropdown dùng ở mọi bộ lọc/form của màn Sổ theo dõi thẻ kho. */
export interface StockCardOption<T = string> {
  label: string;
  value: T;
}

/**
 * Trang dữ liệu trả về từ `PageableResponse` của backend.
 *
 * Backend trả `pageNumber` 0-based còn FE gửi `pagination.page` 1-based (bẫy đã ghi ở
 * `backend/CLAUDE.md §13`) — quy đổi nằm trọn trong facade, component không tự cộng trừ.
 */
export interface StockCardPageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

/** Tham số phân trang + sắp xếp gửi kèm mọi request `/search`. */
export interface StockCardPagingParams {
  /** 1-based — service tự trừ 1 khi dựng body. */
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Chế độ của form thêm/sửa/xem/sao chép — dùng cho cả trang chi tiết lẫn dialog. */
export type StockCardDialogMode = 'add' | 'edit' | 'view' | 'copy';

/**
 * Vùng đang hiển thị của một màn: danh sách hay trang chi tiết.
 *
 * Bám prototype — form thêm/sửa/xem là TRANG RIÊNG có nút "Quay lại danh sách", không phải popup.
 * `create`/`update`/`view` ứng với `#viewForm`/`#viewDetail` của bản mockup.
 */
export type StockCardViewMode = 'list' | 'create' | 'update' | 'view';

/**
 * Trạng thái luồng duyệt của Sổ theo dõi thẻ kho.
 *
 * Mã tiếng Việt không dấu đúng như DB đang lưu (`APPROVAL_STATUS`).
 */
export type StockCardApprovalStatus = 'DuThao' | 'ChoKy' | 'DaKy' | 'ChoDuyet' | 'DaDuyet' | 'TuChoi' | 'DaHuy';

/** Kết quả trả về khi đóng dialog form của màn Sổ theo dõi thẻ kho. */
export interface StockCardDialogResult<T> {
  record?: T;
  savedMode?: StockCardDialogMode;
  /** Người dùng bấm "Xóa" ngay trong dialog xem chi tiết. */
  deleteRequested?: boolean;
}

/**
 * Payload popup "Hình thức trình ký".
 *
 * `INTERNAL` = gửi duyệt trong hệ thống rồi ký số; `EXTERNAL` = văn bản đã được duyệt bên ngoài,
 * người dùng khai lại số + ngày phê duyệt (tệp đính kèm đi theo luồng DOCUMENT riêng).
 */
export interface StockCardSubmitRequest {
  signSubmitMode: 'INTERNAL' | 'EXTERNAL';
  extApprovalNo?: string | null;
  /** ISO `yyyy-MM-dd`. */
  extApprovalDate?: string | null;
}

/**
 * Dữ liệu truyền vào các popup luồng duyệt (Ký số / Từ chối / Hủy): `documentSummary` là phần tóm tắt chứng từ trên
 * dòng "Chứng từ: … (thẻ kiểm kê)" — prototype `getDocSummary` của Thẻ kiểm kê là Thời điểm kiểm kê.
 */
export interface StockCardDocDialogData {
  documentSummary?: string | null;
}
