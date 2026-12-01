/**
 * Kiểu dùng chung cho màn **Thẻ kho** — bản clone riêng của `bin-card`, tách khỏi
 * `features/quality/shared/dto/quality-common.dto.ts` để không phụ thuộc chéo sang phân hệ Quản lý
 * chất lượng hàng.
 */

/** Một dòng dropdown dùng ở mọi bộ lọc/form của màn Thẻ kho. */
export interface BinCardOption<T = string> {
  label: string;
  value: T;
}

/**
 * Trang dữ liệu trả về từ `PageableResponse` của backend.
 *
 * Backend trả `pageNumber` 0-based còn FE gửi `pagination.page` 1-based (bẫy đã ghi ở
 * `backend/CLAUDE.md §13`) — quy đổi nằm trọn trong facade, component không tự cộng trừ.
 */
export interface BinCardPageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

/** Tham số phân trang + sắp xếp gửi kèm mọi request `/search`. */
export interface BinCardPagingParams {
  /** 1-based — service tự trừ 1 khi dựng body. */
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Chế độ của form thêm/sửa/xem/sao chép — dùng cho cả trang chi tiết lẫn dialog. */
export type BinCardDialogMode = 'add' | 'edit' | 'view' | 'copy';

/**
 * Vùng đang hiển thị của một màn: danh sách hay trang chi tiết.
 *
 * Bám prototype — form thêm/sửa/xem là TRANG RIÊNG có nút "Quay lại danh sách", không phải popup.
 * `create`/`update`/`view` ứng với `#viewForm`/`#viewDetail` của bản mockup.
 */
export type BinCardViewMode = 'list' | 'create' | 'update' | 'view';

/**
 * Trạng thái luồng duyệt của Thẻ kho.
 *
 * Mã tiếng Việt không dấu đúng như DB đang lưu (`APPROVAL_STATUS`).
 */
export type BinCardApprovalStatus = 'DuThao' | 'ChoKy' | 'DaKy' | 'ChoDuyet' | 'DaDuyet' | 'TuChoi' | 'DaHuy';

/** Kết quả trả về khi đóng dialog form của màn Thẻ kho. */
export interface BinCardDialogResult<T> {
  record?: T;
  savedMode?: BinCardDialogMode;
}

/**
 * Payload popup "Hình thức trình ký".
 *
 * `INTERNAL` = gửi duyệt trong hệ thống rồi ký số; `EXTERNAL` = văn bản đã được duyệt bên ngoài,
 * người dùng khai lại số + ngày phê duyệt (tệp đính kèm đi theo luồng DOCUMENT riêng).
 */
export interface BinCardSubmitRequest {
  signSubmitMode: 'INTERNAL' | 'EXTERNAL';
  extApprovalNo?: string | null;
  /** ISO `yyyy-MM-dd`. */
  extApprovalDate?: string | null;
}
