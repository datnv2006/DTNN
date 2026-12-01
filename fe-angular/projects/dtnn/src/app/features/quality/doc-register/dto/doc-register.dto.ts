import type { QualityDialogMode, QualityPagingParams } from '../../shared/dto/quality-common.dto';

/**
 * Kiểu dữ liệu màn **Quản lý chứng thư** (`DOC_REGISTER`).
 *
 * Tên field giữ ĐÚNG tên DTO Java của `inventory-service` (`DocRegisterDto`, `DocRegisterOptionsDto`,
 * `DocRegisterTreeDto`…): đổi tên ở lớp wire thì payload gửi lên bị backend bỏ qua IM LẶNG.
 * Ngày là chuỗi ISO `yyyy-MM-dd`; ngày giờ tạo là ISO có giờ.
 */

/** Một tệp đính kèm của chứng thư — `DocRegisterAttachmentDto`. */
export interface DocRegisterAttachment {
  /** Id `DOCUMENT` đã upload. */
  documentId: number;
  /** Tên tài liệu do người dùng nhập. */
  documentName?: string | null;
  /** Các trường dưới chỉ ĐỌC (backend tra từ `DOCUMENT_FILE`). */
  fileId?: number | null;
  fileName?: string | null;
  fileSize?: number | null;
}

/** Một chứng thư — `DocRegisterDto`. Trường ghi "chỉ đọc" do backend tra/bơm lúc trả về. */
export interface DocRegisterRecord {
  id: number;

  contractNo?: string | null;
  /** Chỉ đọc — backend lấy theo Số hợp đồng. */
  contractSignDate?: string | null;

  docTypeCode?: string | null;
  docTypeName?: string | null;

  docNo?: string | null;
  docDate?: string | null;

  /** Chi cục — chỉ đọc: thêm mới backend tự điền theo tài khoản đăng nhập, sửa giữ nguyên. */
  orgUnitId?: number | null;
  orgUnitName?: string | null;

  warehouseId?: number | null;
  warehouseCode?: string | null;
  warehouseName?: string | null;
  /** Nhãn "Mã - Tên" của điểm kho. */
  warehouseLabel?: string | null;

  goodsCategoryId?: number | null;
  goodsCategoryName?: string | null;
  goodsId?: number | null;
  goodsName?: string | null;

  inspectedQty?: number | null;

  supplierId?: number | null;
  supplierName?: string | null;

  /** Tổ chức giám định / thử nghiệm lưu bằng TÊN (Danh mục dùng chung `INSPECTIONORG`). */
  inspectionOrg?: string | null;
  testOrg?: string | null;
  inspectionPlace?: string | null;

  physSampleDate?: string | null;
  physResultDate?: string | null;
  foodSafetySampleDate?: string | null;
  foodSafetyResultDate?: string | null;
  reportDate?: string | null;

  bidPackage?: string | null;
  note?: string | null;
  description?: string | null;

  /** Hiệu lực 1 / Hết hiệu lực 0. */
  status?: number | null;

  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;

  /** Số tài liệu đính kèm — cột "File tài liệu đính kèm" của lưới. */
  attachmentCount?: number | null;
  /** Chỉ có ở chi tiết (`GET /{id}`) và kết quả thêm/sửa. */
  attachments?: DocRegisterAttachment[];
}

/** Một dòng tệp gửi lên khi thêm/sửa: đúng danh sách tài liệu mà bản ghi phải có sau khi lưu. */
export interface DocRegisterAttachmentRequest {
  documentId: number;
  documentName: string | null;
}

/**
 * Body thêm/sửa. KHÔNG mang các trường backend tự quyết: Chi cục, Ngày ký hợp đồng, Trạng thái, tên tra cứu,
 * audit — gửi lên cũng bị bỏ qua nên không khai để khỏi tạo cảm giác client điều khiển được.
 */
export interface DocRegisterRequest {
  id?: number;
  contractNo: string | null;
  docTypeCode: string | null;
  docNo: string | null;
  docDate: string | null;
  warehouseId: number | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  inspectedQty: number | null;
  supplierId: number | null;
  inspectionOrg: string | null;
  testOrg: string | null;
  inspectionPlace: string | null;
  physSampleDate: string | null;
  physResultDate: string | null;
  foodSafetySampleDate: string | null;
  foodSafetyResultDate: string | null;
  reportDate: string | null;
  bidPackage: string | null;
  note: string | null;
  description: string | null;
  /** Chữ đã lưu của ô danh mục không có khóa (bản ghi nhập từ file) — chỉ gửi khi Sửa giữ nguyên chữ đó. */
  docTypeName?: string | null;
  warehouseName?: string | null;
  goodsCategoryName?: string | null;
  goodsName?: string | null;
  supplierName?: string | null;
  attachments: DocRegisterAttachmentRequest[];
}

/** Điều kiện lọc — `DocRegisterFilterRequest`. Mọi điều kiện ghép AND. */
export interface DocRegisterSearchCriteria {
  /** Ô tìm nhanh: Loại chứng từ + Số chứng thư (backend so không dấu, không phân biệt hoa thường). */
  keyword?: string | null;
  warehouseId?: number | null;
  supplierId?: number | null;
  /** TÊN tổ chức giám định đúng như lúc chọn. */
  inspectionOrg?: string | null;
  goodsCategoryId?: number | null;
  goodsId?: number | null;
  contractNo?: string | null;
  bidPackage?: string | null;
  /** `yyyy-MM-dd`. */
  docDateFrom?: string | null;
  docDateTo?: string | null;
  /** Nút cây Loại hàng / Tên hàng — AND với tìm nhanh và lọc nâng cao. */
  treeGoodsCategoryId?: number | null;
  treeGoodsId?: number | null;
}

export type DocRegisterSearchParams = DocRegisterSearchCriteria & QualityPagingParams;

/** Một lựa chọn combobox — `DocRegisterOptionDto`; chỉ trường nào có nghĩa với nguồn đó mới có giá trị. */
export interface DocRegisterOption {
  id?: number | null;
  code?: string | null;
  name?: string | null;
  /** Nhãn hiển thị (Điểm kho "Mã - Tên"); rỗng thì dùng `name`. */
  label?: string | null;
  /** Tên hàng trỏ về Loại hàng để cascade. */
  parentId?: number | null;
  /** Số hợp đồng trả ngày ký (`yyyy-MM-dd`). */
  date?: string | null;
}

/** Trọn bộ nguồn combobox của màn — `DocRegisterOptionsDto`, nạp MỘT lần cho cả form lẫn lọc nâng cao. */
export interface DocRegisterOptions {
  docTypes: DocRegisterOption[];
  contracts: DocRegisterOption[];
  warehouses: DocRegisterOption[];
  suppliers: DocRegisterOption[];
  inspectionOrgs: DocRegisterOption[];
  goodsCategories: DocRegisterOption[];
  goods: DocRegisterOption[];
  bidPackages: string[];
  /** Chi cục của tài khoản đăng nhập; null khi backend không xác định được. */
  currentOrgUnitId?: number | null;
  currentOrgUnitName?: string | null;
}

/** Nút Tên hàng của cây — `DocRegisterTreeDto.GoodsNode`. */
export interface DocRegisterTreeGoods {
  id: number;
  code?: string | null;
  name?: string | null;
  count: number;
}

/** Nút Loại hàng của cây — `DocRegisterTreeDto.CategoryNode`. */
export interface DocRegisterTreeCategory {
  id: number;
  code?: string | null;
  name?: string | null;
  count: number;
  goods: DocRegisterTreeGoods[];
}

/** Cây Loại hàng / Tên hàng. Số đếm = TOÀN BỘ chứng thư, không đổi theo bộ lọc. */
export interface DocRegisterTree {
  total: number;
  categories: DocRegisterTreeCategory[];
}

/**
 * Nút đang chọn trên cây. Cả hai `null` = "Tất cả chứng thư"; chỉ `categoryId` = một Loại hàng;
 * có cả `goodsId` = một Tên hàng (kèm Loại hàng cha).
 */
export interface DocRegisterTreeSelection {
  categoryId: number | null;
  goodsId: number | null;
}

/** Kết quả "Nhập từ file" — `DocRegisterImportResultDto`. */
export interface DocRegisterImportResult {
  imported: number;
  skipped: number;
  /** Lý do bỏ qua từng dòng, đã kèm số dòng trong file ("Dòng 5: ..."). */
  errors: string[];
}

/** Tài liệu vừa upload qua `/documents/upload` (mỗi dòng bảng đính kèm = một DOCUMENT). */
export interface DocRegisterUploadedDocument {
  documentId: number;
  documentName: string;
  fileId: number | null;
  fileName: string;
  fileSize: number | null;
}

/** Dữ liệu facade truyền vào popup Thêm/Sửa/Xem. */
export interface DocRegisterFormDialogData {
  /** `add` | `edit` | `view`. */
  mode: QualityDialogMode;
  /** Bản ghi ĐẦY ĐỦ (kèm tệp đính kèm) khi sửa/xem; trống khi thêm mới. */
  record?: DocRegisterRecord;
  options: DocRegisterOptions;
}
