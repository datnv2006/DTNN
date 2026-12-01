import type {
  QualityApprovalStatus,
  QualityDialogMode,
  QualityDialogResult,
  QualityPagingParams,
  QualitySubmitRequest,
} from '../../shared/dto/quality-common.dto';

/**
 * Tab nội dung của màn Quản lý bảo hành bảo dưỡng.
 *
 * `tra-cuu-bh` là tab CHỈ ĐỌC (prototype `script.js:54` đặt `readOnly: true`): chỉ tra cứu, không
 * có Thêm mới/Sửa/Xóa và dòng không mở được chi tiết.
 */
export type MaintenanceTabKey = 'bao-hanh' | 'bao-duong' | 'tra-cuu-bh';

/**
 * Hồ sơ bảo hành / phiếu bảo dưỡng (`EQUIPMENT_MAINTENANCE`) — khớp `EquipmentMaintenanceDto`.
 *
 * Một bảng phục vụ cả hai nghiệp vụ, tách bằng `serviceType`. FE không gửi `direction`: backend ép
 * `NONE` cho chứng từ của phân hệ chất lượng.
 */
export interface MaintenanceRecord {
  id: number;
  /** `WARRANTY` = hồ sơ bảo hành, `MAINTENANCE` = phiếu bảo dưỡng. */
  serviceType?: string | null;
  /** Mã chứng từ (BBKTBH cho bảo hành) — CHỈ ĐỌC, backend suy từ `serviceType`. */
  docTypeCode?: string | null;
  /** Số hồ sơ — backend tự sinh khi để trống (BH-yyyy-nnnn). */
  docNo?: string | null;
  docDate?: string | null;
  approvedDate?: string | null;
  dispatchNo?: string | null;
  planYear?: number | null;

  /** Số kế hoạch -> PLAN (import-service). */
  planId?: number | null;
  decisionId?: number | null;
  /** Số lệnh -> STOCK_ORDER (import-service). */
  orderId?: number | null;

  goodsCategoryId?: number | null;
  /** Loại vật tư - thiết bị — CHỈ ĐỌC. */
  goodsCategoryName?: string | null;
  goodsId?: number | null;
  /** Tên hàng — CHỈ ĐỌC, backend tra từ GOODS. */
  goodsName?: string | null;
  /** Mã hàng (GOODS_CODE) — CHỈ ĐỌC; panel THÔNG TIN BẢO HÀNH hiện làm "Mã thiết bị". */
  goodsCode?: string | null;
  equipmentTypeId?: number | null;
  equipmentTypeName?: string | null;
  equipmentCode?: string | null;
  /** Số serial lô (kiểu 1) / Số serial tổng (kiểu 2, 3) — nhãn theo `serialType`. */
  serialNo?: string | null;
  /** Kiểu quản lý serial: `1` theo lô hàng · `2` theo thiết bị · `3` theo thiết bị và bộ phận (Danh mục `SERIAL_TYPE`). */
  serialType?: string | null;
  /** Số lượng theo lô — chỉ có khi `serialType = 1`. */
  lotQty?: number | null;
  /** Bộ phận thiết bị — chỉ có dòng khi `serialType = 3`; backend luôn trả mảng. */
  parts?: MaintenancePart[] | null;

  /** Nút kho được ghi (ngăn/lô, hoặc kho / điểm kho nếu chưa chọn cấp dưới). */
  warehouseId?: number | null;
  /** Các trường kho dưới đây — CHỈ ĐỌC, backend leo cây kho từ `warehouseId`. */
  siteId?: number | null;
  siteName?: string | null;
  buildingId?: number | null;
  warehouseName?: string | null;
  branchName?: string | null;
  binName?: string | null;
  keeper?: string | null;

  importDate?: string | null;
  warrantyMonths?: number | null;
  warrantyStartDate?: string | null;
  warrantyEndDate?: string | null;
  /** NOT_STARTED | ACTIVE | NEAR_EXPIRY | EXPIRED — backend tính theo ngày xem. */
  warrantyState?: string | null;
  /** PERIODIC | INCIDENT | REPAIR. */
  warrantyType?: string | null;
  warrantyForm?: string | null;
  warrantyCondition?: string | null;

  /** Nhà cung cấp thiết bị. */
  partnerOrg?: string | null;
  /** Số hợp đồng — ô chính của tab Bảo hành (đặc tả 30/09): chọn hợp đồng → tự điền Loại VTTB + Tên hàng. */
  contractNo?: string | null;
  contractSignDate?: string | null;
  /** Đơn vị quản lý sử dụng thiết bị. */
  managingOrg?: string | null;
  /** Đơn vị bảo hành. */
  providerOrg?: string | null;
  providerAddress?: string | null;

  defectDesc?: string | null;
  resultDesc?: string | null;
  acceptanceResult?: string | null;
  serviceFromDate?: string | null;
  serviceToDate?: string | null;

  maintenanceType?: string | null;
  maintenanceCycle?: string | null;
  maintenanceCycleMonths?: number | null;
  lastMaintenanceDate?: string | null;
  nextMaintenanceDate?: string | null;
  maintenanceContent?: string | null;
  maintenanceResult?: string | null;
  storekeeper?: string | null;

  abstractText?: string | null;
  note?: string | null;
  /** Chỉ đổi qua API gửi duyệt / phê duyệt / từ chối / hủy. */
  approvalStatus?: QualityApprovalStatus | null;
  signSubmitMode?: string | null;
  extApprovalNo?: string | null;
  extApprovalDate?: string | null;
  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;

  /** Hãng sản xuất. */
  manufacturer?: string | null;
  /** Năm sản xuất — thuộc tính của hàng hóa. */
  manufactureYear?: string | number | null;
  /** Xuất xứ — thuộc tính của hàng hóa. */
  origin?: string | null;
  /** Số lần đã bảo hành — backend đếm theo số serial. */
  serviceCount?: number | null;
}

/** Một dòng "Bộ phận thiết bị" (`EQUIPMENT_MAINTENANCE_PART`) — khớp `EquipmentMaintenancePartDto`. */
export interface MaintenancePart {
  id?: number | null;
  /** STT dòng (1..n) — backend đánh lại khi lưu. */
  rowNo?: number | null;
  partName?: string | null;
  partSerialNo?: string | null;
}

export interface WarrantyLookupStatistics {
  totalEquipment: number;
  activeWarranty: number;
  notStartedWarranty: number;
  nearExpiryWarranty: number;
  expiredWarranty: number;
}

/**
 * Payload create/update — giống bản ghi danh sách nhưng `id` TÙY CHỌN.
 *
 * Tách riêng thay vì cho `MaintenanceRecord.id` optional: dòng trong danh sách luôn có id (lưới và
 * chọn nhiều dòng dựa vào đó), chỉ lúc tạo mới là chưa có.
 */
export type MaintenanceRequest = Omit<MaintenanceRecord, 'id'> & { id?: number };

export interface MaintenanceSearchCriteria {
  keyword?: string | null;
  /** Ép theo tab đang mở, người dùng không sửa trực tiếp. */
  serviceType?: string | null;
  /** Điểm kho — backend lọc cả các nút con. */
  siteId?: number | null;
  goodsCategoryId?: number | null;
  warrantyState?: string | null;
  approvalStatus?: string | null;
  /** Khoảng ngày lọc — trường áp dụng đổi theo tab (xem `MAINTENANCE_TABS`). */
  fromDate?: string | null;
  toDate?: string | null;

  // ----- Các trường mở rộng cho tab Tra cứu thông tin BH -----
  equipmentCode?: string | null;
  equipmentName?: string | null;
  equipmentTypeId?: number | null;
  buildingId?: number | null;
  warehouseId?: number | null;
  partnerOrg?: string | null;
  serialNo?: string | null;
  warrantyType?: string | null;
  importDateFrom?: string | null;
  importDateTo?: string | null;
  warrantyStartDateFrom?: string | null;
  warrantyStartDateTo?: string | null;
  warrantyEndDateFrom?: string | null;
  warrantyEndDateTo?: string | null;
}

export type MaintenanceSearchParams = MaintenanceSearchCriteria & QualityPagingParams;

export interface MaintenanceFormDialogData {
  mode: QualityDialogMode;
  tab: MaintenanceTabKey;
  editData?: MaintenanceRecord;
}

/**
 * Lựa chọn của người dùng ở popup "Hình thức gửi duyệt" (+ popup "Gửi duyệt — Ký số" khi trong hệ thống) — tab Bảo hành.
 * `file` chỉ có khi gửi bên ngoài (văn bản phê duyệt đã ký).
 */
export interface WarrantySubmitChoice {
  request: QualitySubmitRequest;
  file?: File | null;
}

/**
 * Kết quả trang form: `submitAfterSave` = người dùng bấm "Lưu và gửi duyệt". Tab Bảo hành chốt hình thức gửi duyệt + ký số
 * TRƯỚC khi lưu (md: "Xác nhận → người lập nhập PIN … rồi lưu") nên kèm `submitChoice`.
 */
export type MaintenanceSavedResult = QualityDialogResult<MaintenanceRecord> & {
  submitAfterSave?: boolean;
  submitChoice?: WarrantySubmitChoice;
};

export interface WarrantyLogDialogData {
  rows: MaintenanceRecord[];
  /** Chưa chọn Loại vật tư thiết bị — hiện thông báo thay vì bảng rỗng. */
  noCategory: boolean;
}

/**
 * Một dòng hàng của hợp đồng (`GET /equipment-maintenance/warranty-contracts`). Một hợp đồng nhiều
 * dòng hàng thì trả nhiều bản ghi cùng `contractNo` — FE gom lại.
 */
/** Thời hạn bảo hành theo tồn kho chi tiết (STOCK_INVENTORY_DETAIL) của hàng tại vị trí kho. */
export interface WarrantyStockInfo {
  warrantyStartDate?: string | null;
  warrantyEndDate?: string | null;
  warrantyMonths?: number | null;
  serialNo?: string | null;
}

export interface WarrantyContractOption {
  contractNo: string;
  contractSignDate?: string | null;
  contractName?: string | null;
  /** Bên B — tự điền Đơn vị bảo hành khi Loại bảo hành = Theo HĐ. */
  supplierName?: string | null;
  supplierAddress?: string | null;
  goodsCategoryId?: number | null;
  goodsId?: number | null;
  goodsName?: string | null;
  manufactureYear?: number | null;
  origin?: string | null;
}

/**
 * Một dòng Khung 3 "File tài liệu đính kèm" (tab Bảo hành, đặc tả 30/09): Loại hàng · Tên hàng ·
 * Đơn vị cấp · tệp. Mỗi dòng là 1 DOCUMENT gắn vào hồ sơ qua DOCUMENT_LINK.
 */
export interface WarrantyAttachmentRow {
  /** Khóa tạm để `@for` theo dõi dòng trước khi có `documentId`. */
  key: string;
  documentId?: number | null;
  fileId?: number | null;
  goodsCategoryId: number | null;
  goodsId: number | null;
  /** Mã đơn vị cấp — danh mục dùng chung `INSPECTIONORG`. */
  issuer: string | null;
  fileName: string;
  /** Tệp mới chọn, chưa upload. */
  file?: File | null;
}
