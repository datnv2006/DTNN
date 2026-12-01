export interface Strategic {
    strategicId: number
    code: string
    name: string
    //Mã loại hàng hóa - raw id tham chiếu GOODS_CATEGORY (bắt buộc). */
    categoryCode: number
    // Tên loại hàng hóa — BE trả kèm ở /search */
    categoryName: string
    //Mã hàng hóa - raw id tham chiếu GOODS (bắt buộc). */
    goodsId: number
    // Tên hàng hóa — BE trả kèm ở /search */
    goodsName: string
    //Mã hàng hóa
    goodsCode: string
    planningYear: number
    startingFrom: string
    startingTo: string
    // Đơn vị phụ trách — raw id tham chiếu WAREHOUSE (bắt buộc). */
    responsibleUnit: number
    // Tên đơn vị phụ trách — BE trả kèm ở /search */
    responsibleUnitName: string
    reserveTarget: number
    content: string
    status: number
    createdBy?: string
    createdAt?: string
    updatedBy?: string
    updatedAt?: string
}

export interface StrategicSearchCriteria {
  /** Tìm nhanh — backend quét GỘP `type` OR `code` OR `name` OR `status` (MD §Vùng tìm kiếm). */
  keyword?: string | null;
  code?: string | null;
  name?: string | null;
  status?: number | null;
}

export interface StrategicSearchParams extends StrategicSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface StrategicRequest {
    strategicId?: number
    code: string
    name: string
    categoryCode: number
    goodsId: number
    status: number
    planningYear: number
    startingFrom: string
    startingTo: string
    responsibleUnit: number
    reserveTarget: number
    content: string
}

export interface StrategicPageResponse {
  content: Strategic[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}

/**
 * `view` = chế độ chỉ đọc (prototype `DanhMucDungChung` mode `view`).
 * `copy` = nhân bản; theo Rule §11.1 nút này nằm trong menu ⋮, không hiện trực tiếp trên dòng.
 */
export type StrategicDialogMode = 'add' | 'edit' | 'view' | 'copy';

export interface StrategicFormDialogData {
  mode: StrategicDialogMode;
  editData?: Strategic;
}
export interface GoodsDto {
  id: number;
  name: string;
  code: string;
}

/**
 * Kết quả popup trả về khi đóng. `null` = người dùng bấm Hủy/Đóng, không có gì xảy ra.
 */
export interface StrategicDialogResult {
  /** Bản ghi vừa lưu. */
  record?: Strategic;
  /**
   * Chế độ **lúc bấm Lưu** — có thể KHÁC chế độ lúc mở popup, vì ở chế độ Xem bấm "Sửa" là
   * chuyển sang sửa ngay tại chỗ (không đóng popup). Facade cần giá trị này để chọn đúng câu
   * thông báo; bám theo mode lúc mở sẽ báo "Thêm mới thành công" cho một lượt cập nhật.
   */
  savedMode?: StrategicDialogMode;
  /** Bấm **Xóa** ở chế độ Xem — popup đóng, facade mở hộp xác nhận rồi mới gọi API. */
  deleteRequested?: boolean;
}
