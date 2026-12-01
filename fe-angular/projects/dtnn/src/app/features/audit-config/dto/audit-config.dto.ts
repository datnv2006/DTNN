/** Cờ CHAR(1) của backend — chỉ 2 giá trị hợp lệ (xem `AuditConfig.Hiệu lực/Hết hiệu lực`). */
export type AuditFlag = 'Y' | 'N';

/**  
 * DTO cấu hình audit theo bảng.
 * @param id ID của bản ghi.
 * @param entityName Tên CLASS JPA (khoá so khớp của `EntityAuditListener`).
 * @param tableName Tên bảng DB.
 * @param enabled Cờ Hiệu lực/Hết hiệu lực.
 * @param logInsert Cờ Hiệu lực/Hết hiệu lực.
 * @param logUpdate Cờ Hiệu lực/Hết hiệu lực.
 * @param logDelete Cờ Hiệu lực/Hết hiệu lực.
 * @param createdBy Người tạo (khi tạo bản ghi).
 * @param createdAt Thời gian tạo (khi tạo bản ghi).
 * @param updatedBy Người cập nhật (khi cập nhật bản ghi).
 * @param updatedAt Thời gian cập nhật (khi cập nhật bản ghi).
*/
export interface AuditConfig {
  id: number;
  entityName: string;
  tableName: string | null;
  enabled: AuditFlag;
  logInsert: AuditFlag;
  logUpdate: AuditFlag;
  logDelete: AuditFlag;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;
  _loading?: boolean;
}

/** Điều kiện lọc.
 * @param keyword Từ khóa tìm kiếm.
 * @param enabled Cờ Hiệu lực/Hết hiệu lực.
 */
export interface AuditConfigSearchCriteria {
  keyword?: string | null;
  enabled?: AuditFlag | null;
}

/** Tham số tìm kiếm.
 * @param page Số trang.
 * @param pageSize Số lượng bản ghi trên một trang.
 * @param sortField Trường sắp xếp.
 * @param sortDirection Hướng sắp xếp.
 */
export interface AuditConfigSearchParams extends AuditConfigSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Response trả về khi tìm kiếm.
 * @param content Danh sách bản ghi.
 * @param totalElements Tổng số bản ghi.
 * @param totalPages Tổng số trang.
 * @param pageNumber Số trang hiện tại.
 * @param pageSize Số lượng bản ghi trên một trang.
 * @param numberOfElements Số lượng bản ghi trên trang hiện tại.
 */
export interface AuditConfigPageResponse {
  content: AuditConfig[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
  numberOfElements: number;
}

/**
 * Payload thêm/sửa.
 * @param entityName Tên CLASS JPA (khoá so khớp của `EntityAuditListener`).
 * @param tableName Tên bảng DB.
 * @param enabled Cờ Hiệu lực/Hết hiệu lực.
 * @param logInsert Cờ Hiệu lực/Hết hiệu lực.
 * @param logUpdate Cờ Hiệu lực/Hết hiệu lực.
 * @param logDelete Cờ Hiệu lực/Hết hiệu lực.
 */
export interface AuditConfigRequest {
  entityName: string;
  tableName?: string | null;
  enabled: AuditFlag;
  logInsert: AuditFlag;
  logUpdate: AuditFlag;
  logDelete: AuditFlag;
}

/** Chế độ dialog thêm/sửa.
 * @param ADD Chế độ thêm.
 * @param EDIT Chế độ sửa.
 */
export type AuditConfigDialogMode = 'ADD' | 'EDIT';

/** Dữ liệu dialog thêm/sửa.
 * @param mode Chế độ dialog.
 * @param editData Dữ liệu sửa.
 */
export interface AuditConfigFormDialogData {
  mode: AuditConfigDialogMode;
  editData?: AuditConfig;
}
