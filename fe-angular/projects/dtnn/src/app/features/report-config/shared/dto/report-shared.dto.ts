/**
 * Kiểu dùng chung cho 6 màn của phân hệ Báo cáo động.
 *
 * Khớp `library/fis-common` của backend: `SearchRequest<Filter>` → `PageableResponse<Dto>`
 * (xem Rule/backend.md §7.1).
 */

/** Envelope phân trang backend trả về. */
export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  /** 0-based (backend đếm từ 0; `CDTNNPaginator` cũng đếm từ 0). */
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}

/** Item dropdown backend trả về (`/options`). `parentId` chỉ có ở nhóm báo cáo. */
export interface ReportOption {
  id: number;
  code: string;
  name: string;
  parentId?: number | null;
}

/** Phần phân trang + sắp xếp mà mọi màn danh sách gửi lên. */
export interface PageableParams {
  /** 1-based khi gửi API (facade cộng +1 từ trang 0-based của paginator). */
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Chế độ mở dialog thêm/sửa/nhân bản. */
export type ReportDialogMode = 'add' | 'edit' | 'copy';

/** Option cho `cmm-select`. */
export interface SelectOption<T = number> {
  label: string;
  value: T;
}

/**
 * Backend bọc các giá trị "trần" vào object thay vì trả thẳng.
 *
 * <p><b>Lý do phải nhớ:</b> `AppHttpApiService.transformerResponse` bóc envelope bằng
 * `response?.data ? response.data : response` — `data` là chuỗi rỗng / `0` / `null` thì biểu thức
 * rơi vào nhánh sau và FE nhận về **NGUYÊN cả envelope** chứ không phải giá trị. Bọc trong object
 * là cách backend né bẫy đó, nên FE phải khai đúng kiểu bọc.</p>
 */
export interface DesignTemplatePayload {
  designTemplate: string;
}

/** Kết quả `POST /report-parameter/check-position`. `-1` = ô còn trống. */
export interface PositionConflictPayload {
  conflictParamId: number;
}

/** Không có tham số nào đang chiếm ô đó. */
export const NO_POSITION_CONFLICT = -1;
