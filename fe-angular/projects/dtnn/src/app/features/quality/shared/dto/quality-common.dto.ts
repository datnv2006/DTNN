/**
 * Kiểu dùng chung cho 7 màn của phân hệ **Quản lý chất lượng hàng**.
 *
 * Tên field giữ ĐÚNG tên DTO Java của `control-quality` (`criteriaSetId`, `criteriaGroup`,
 * `warrantyEndDate`…). Không dịch sang tiếng Việt ở lớp wire: form khai tên tiếng Việt thì payload
 * gửi lên bị backend bỏ qua IM LẶNG. Lớp tiếng Việt (nếu cần) đặt ở DTO hiển thị của từng màn và
 * alias trong service.
 */

/** Một dòng dropdown dùng ở mọi bộ lọc/form của phân hệ. */
export interface QualityOption<T = string> {
  label: string;
  value: T;
}

/**
 * Trang dữ liệu trả về từ `PageableResponse` của backend.
 *
 * Backend trả `pageNumber` 0-based còn FE gửi `pagination.page` 1-based (bẫy đã ghi ở
 * `backend/CLAUDE.md §13`) — quy đổi nằm trọn trong facade, component không tự cộng trừ.
 */
export interface QualityPageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

/** Tham số phân trang + sắp xếp gửi kèm mọi request `/search`. */
export interface QualityPagingParams {
  /** 1-based — service tự trừ 1 khi dựng body. */
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Chế độ của form thêm/sửa/xem/sao chép — dùng cho cả trang chi tiết lẫn dialog. */
export type QualityDialogMode = 'add' | 'edit' | 'view' | 'copy';

/**
 * Vùng đang hiển thị của một màn: danh sách hay trang chi tiết.
 *
 * Bám prototype — form thêm/sửa/xem là TRANG RIÊNG có nút "Quay lại danh sách", không phải popup.
 * `create`/`update`/`view` ứng với `#viewForm`/`#viewDetail` của bản mockup.
 */
export type QualityViewMode = 'list' | 'create' | 'update' | 'view';

/**
 * Trạng thái luồng duyệt của chứng từ chất lượng.
 *
 * Mã tiếng Việt không dấu đúng như DB đang lưu (`APPROVAL_STATUS`). Vốn khớp `ApprovalStatus` của
 * `features/import-goods` — phân hệ đó đã xoá 22/09 nên danh sách này TỰ GIỮ, không còn nguồn đối
 * chiếu trong code: căn cứ duy nhất còn lại là giá trị `APPROVAL_STATUS` thật trong DB.
 */
export type QualityApprovalStatus = 'DuThao' | 'ChoKy' | 'DaKy' | 'ChoDuyet' | 'DaDuyet' | 'TuChoi' | 'DaHuy';

/** Kết quả trả về khi đóng dialog form của phân hệ. */
export interface QualityDialogResult<T> {
  record?: T;
  savedMode?: QualityDialogMode;
  /** Người dùng bấm "Xóa" ngay trong dialog xem chi tiết. */
  deleteRequested?: boolean;
}

/**
 * Dòng đính kèm chung (`DOCUMENT_FILE`) — 4 màn có khối "Tài liệu đính kèm" dùng chung kiểu này.
 */
export interface QualityAttachment {
  fileId?: number;
  documentId?: number;
  fileName?: string | null;
  fileSize?: number | null;
  contentType?: string | null;
  /** Nội dung/diễn giải của tài liệu — cột "Nội dung" trên lưới đính kèm của prototype. */
  description?: string | null;
  uploadedAt?: string | null;
  uploadedBy?: string | null;
}

/**
 * Payload popup "Hình thức gửi duyệt" — dùng chung cho mọi chứng từ của phân hệ.
 *
 * `INTERNAL` = gửi duyệt trong hệ thống rồi ký số; `EXTERNAL` = văn bản đã được duyệt bên ngoài,
 * người dùng khai lại số + ngày phê duyệt (tệp đính kèm đi theo luồng DOCUMENT riêng).
 */
export interface QualitySubmitRequest {
  signSubmitMode: 'INTERNAL' | 'EXTERNAL';
  extApprovalNo?: string | null;
  /** ISO `yyyy-MM-dd`. */
  extApprovalDate?: string | null;
}
