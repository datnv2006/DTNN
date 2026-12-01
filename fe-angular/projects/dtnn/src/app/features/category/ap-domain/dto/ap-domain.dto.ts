export interface ApDomain {
  id: number;
  type: string;
  code: string;
  name: string;
  value?: string;
  /** Mô tả — textarea, không bắt buộc (`AP_DOMAIN.DESCRIPTION VARCHAR2(500)`). */
  description?: string;
  status: number;
  createdBy?: string;
  /** Chuỗi ISO-8601 do backend sinh — hiển thị qua `formatDate` (Rule §11.2). */
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
}

export interface ApDomainSearchCriteria {
  /** Tìm nhanh — backend quét GỘP `type` OR `code` OR `name` OR `value` (MD §Vùng tìm kiếm). */
  keyword?: string | null;
  type?: string | null;
  code?: string | null;
  name?: string | null;
  status?: number | null;
}

export interface ApDomainSearchParams extends ApDomainSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface ApDomainRequest {
  id?: number;
  type: string;
  code: string;
  name: string;
  value?: string;
  description?: string;
  /**
   * KHÔNG còn ô nhập trên form (`danh-muc-dung-chung.md` §Biểu mẫu chi tiết chỉ có 5 trường, không
   * có Trạng thái). Thêm mới luôn gửi `ACTIVE`; sửa gửi lại giá trị đang có của bản ghi. Đổi trạng
   * thái đi qua nút **Xóa** trên lưới (xóa mềm `STATUS = 0`).
   */
  status: number;
}

export interface ApDomainPageResponse {
  content: ApDomain[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

/**
 * `view` = chế độ chỉ đọc (prototype `DanhMucDungChung` mode `view`).
 * `copy` = nhân bản; theo Rule §11.1 nút này nằm trong menu ⋮, không hiện trực tiếp trên dòng.
 */
export type ApDomainDialogMode = 'add' | 'edit' | 'view' | 'copy';

export interface ApDomainFormDialogData {
  mode: ApDomainDialogMode;
  editData?: ApDomain;
}

/**
 * Kết quả popup trả về khi đóng. `null` = người dùng bấm Hủy/Đóng, không có gì xảy ra.
 */
export interface ApDomainDialogResult {
  /** Bản ghi vừa lưu. */
  record?: ApDomain;
  /** Chế độ lúc bấm Lưu — facade dùng để chọn câu thông báo (thêm mới / cập nhật). */
  savedMode?: ApDomainDialogMode;
}
