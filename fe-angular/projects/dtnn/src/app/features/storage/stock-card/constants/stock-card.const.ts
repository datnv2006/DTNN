import { APPROVAL_STATUS } from '../../shared/constants/storage.const';
import type { StockCardOption } from '../dto/stock-card-common.dto';
import type { StockCardFlow } from '../dto/stock-card.dto';

/**
 * Endpoint Thẻ kiểm kê (`inventory-service` → `StockCardController`, route gateway `/inventory/**`).
 *
 * Chuyển từ `inout-service` (`/inout/**`) sang `inventory-service` 2026-09-29 — cùng lúc
 * `inout-service` đổi tên `config-engine-service`, `control-quality` đổi tên `inventory-service`.
 * Upload văn bản phê duyệt đi theo sang `DocumentController` của inventory-service vì
 * `DOCUMENT_LINK` được ghi ở chính service xử lý trình duyệt.
 *
 * Khai TẠI CHỖ thay vì thêm vào `core/api.dtnn.const.ts` (file dùng chung toàn app).
 */
const INVENTORY_API = '/inventory/api';

export const STOCK_CARD_API = {
  search: `${INVENTORY_API}/stock-card/search`,
  byId: `${INVENTORY_API}/stock-card/{id}`,
  create: `${INVENTORY_API}/stock-card/create`,
  update: `${INVENTORY_API}/stock-card/update`,
  delete: `${INVENTORY_API}/stock-card/delete/{id}`,
  deleteMany: `${INVENTORY_API}/stock-card/delete-many`,
  export: `${INVENTORY_API}/stock-card/export`,
  lotPrices: `${INVENTORY_API}/stock-card/lot-prices?warehouseId={warehouseId}&goodsCategoryId={goodsCategoryId}`,
  lotStock: `${INVENTORY_API}/stock-card/lot-stock?warehouseId={warehouseId}&goodsCategoryId={goodsCategoryId}&unitPrices={unitPrices}&cutoffTime={cutoffTime}`,
  submit: `${INVENTORY_API}/stock-card/{id}/submit`,
  approve: `${INVENTORY_API}/stock-card/{id}/approve`,
  reject: `${INVENTORY_API}/stock-card/{id}/reject`,
  cancel: `${INVENTORY_API}/stock-card/{id}/cancel`,
  /** Upload văn bản phê duyệt (trình duyệt bên ngoài) — `DocumentController` của inventory-service. */
  documentUpload: `${INVENTORY_API}/documents/upload`,
} as const;

export const STOCK_CARD_REQUEST_ID = {
  SEARCH: 'STOCK_CARD_SEARCH',
  BY_ID: 'STOCK_CARD_BY_ID',
  CREATE: 'STOCK_CARD_CREATE',
  UPDATE: 'STOCK_CARD_UPDATE',
  DELETE: 'STOCK_CARD_DELETE',
  DELETE_MANY: 'STOCK_CARD_DELETE_MANY',
  EXPORT: 'STOCK_CARD_EXPORT',
  UOM: 'STOCK_CARD_UOM',
  LOT_PRICES: 'STOCK_CARD_LOT_PRICES',
  LOT_STOCK: 'STOCK_CARD_LOT_STOCK',
  SUBMIT: 'STOCK_CARD_SUBMIT',
  APPROVE: 'STOCK_CARD_APPROVE',
  REJECT: 'STOCK_CARD_REJECT',
  CANCEL: 'STOCK_CARD_CANCEL',
  UPLOAD_DOCUMENT: 'STOCK_CARD_UPLOAD_DOCUMENT',
} as const;

/** Loại tài liệu khi upload văn bản phê duyệt (trình duyệt bên ngoài) — khớp `DocLinkRole.EXTERNAL_APPROVAL` của BE. */
export const STOCK_CARD_APPROVAL_DOCUMENT_TYPE = 'EXTERNAL_APPROVAL';

/** Định dạng file cho phép khi tải văn bản phê duyệt (ô chọn file của popup Hình thức trình ký). */
export const STOCK_CARD_APPROVAL_FILE_ACCEPT = '.pdf,.doc,.docx,.jpg,.jpeg,.png';

/** AP_DOMAIN TYPE của ĐVT (`STOCK_LEDGER.UOM` tham chiếu mềm theo mã). */
export const STOCK_CARD_UOM_TYPE = 'UOM';

/**
 * ĐVT dự phòng khi AP_DOMAIN `UOM` chưa có dữ liệu — lấy đúng `DVT_OPTIONS` của 2 prototype
 * (`The-kiem-ke-luong-thuc/script.js`, `The-kiem-ke-vat-tu/script.js`).
 */
export const STOCK_CARD_FALLBACK_UOM: Readonly<Record<StockCardFlow, StockCardOption[]>> = {
  BULK: [
    { value: 'Kg', label: 'Kg' },
    { value: 'Tấn', label: 'Tấn' },
  ],
  EQUIPMENT: [
    { value: 'chiếc', label: 'chiếc' },
    { value: 'bộ', label: 'bộ' },
  ],
};

export const STOCK_CARD_MAX_LENGTH = {
  search: 200,
  goodsName: 255,
  goodsCode: 50,
  description: 1000,
} as const;

/**
 * Thao tác theo trạng thái (state machine `StockCardWorkflowSupport`, xem
 * `docs/superpowers/specs/2026-09-28-the-kiem-ke-luong-duyet-design.md`):
 * DuThao --submit--> ChoDuyet --approve/reject--> DaDuyet/TuChoi; DaDuyet --cancel--> DaHuy.
 * Gom vào đây, không rải if theo trạng thái ở template.
 */
export const STOCK_CARD_PERMISSION = {
  canEdit: (status?: string | null) => (status ?? APPROVAL_STATUS.DRAFT) === APPROVAL_STATUS.DRAFT,
  canDelete: (status?: string | null) => (status ?? APPROVAL_STATUS.DRAFT) === APPROVAL_STATUS.DRAFT,
  canSubmit: (status?: string | null) => (status ?? APPROVAL_STATUS.DRAFT) === APPROVAL_STATUS.DRAFT,
  isPending: (status?: string | null) => status === APPROVAL_STATUS.PENDING,
  /** Hủy: Đã duyệt và chỉ người đã Phê duyệt gần nhất (`cancellable` do BE tính; thiếu cờ thì không chặn). */
  canCancel: (status?: string | null, cancellable?: boolean | null) =>
    status === APPROVAL_STATUS.APPROVED && cancellable !== false,
} as const;

/** Trạng thái hiển thị ở ô lọc — 5 trạng thái của luồng duyệt chung QL nhập hàng. */
export const STOCK_CARD_STATUS_OPTIONS: StockCardOption[] = [
  { value: APPROVAL_STATUS.DRAFT, label: 'Dự thảo' },
  { value: APPROVAL_STATUS.PENDING, label: 'Chờ duyệt' },
  { value: APPROVAL_STATUS.APPROVED, label: 'Đã duyệt' },
  { value: APPROVAL_STATUS.REJECTED, label: 'Từ chối' },
  { value: APPROVAL_STATUS.CANCELLED, label: 'Đã hủy' },
];

/**
 * Nhãn màn — viết thẳng tiếng Việt như `WAREHOUSE_INSPECTION_TABS`, không thêm khóa vào
 * `public/translate/vi.json` (file dùng chung).
 */
export const STOCK_CARD_LABEL = {
  title: 'Thẻ kiểm kê',
  /** Tiêu đề màn theo key route — khớp nhãn menu (`migrate-261006-menu-the-kiem-ke-2-man.sql`). */
  titleByFlow: {
    BULK: 'Thẻ kiểm kê - Lương thực, Muối',
    EQUIPMENT: 'Thẻ kiểm kê - Vật tư',
  },
  addTitle: 'Tạo mới thẻ kiểm kê',
  quickPlaceholder: 'Tìm kiếm tên hàng, nhà kho, điểm kho',
  goodsNamePlaceholder: 'Nhập tên hàng',
  showAdvanced: 'Lọc nâng cao',
  hideAdvanced: 'Ẩn lọc nâng cao',
  goodsCategory: 'Loại hàng',
  cutoffTime: 'Thời điểm kiểm kê',
  goodsName: 'Tên hàng',
  goodsCode: 'Mã số',
  branch: 'Chi cục',
  site: 'Điểm kho',
  building: 'Nhà kho',
  compartment: 'Ngăn',
  lot: 'Lô',
  location: 'Đơn vị/vị trí lưu kho',
  locationPlaceholder: '-- Chọn điểm kho / nhà kho / ngăn-lô --',
  locationSearch: 'Tìm điểm kho, nhà kho, ngăn/lô',
  locationClear: 'Bỏ chọn',
  locationRequired: 'Vui lòng chọn đơn vị/vị trí lưu kho (tối thiểu đến cấp ngăn)',
  unitPrice: 'Đơn giá',
  bookQty: 'Số lượng tồn (hệ thống tính)',
  actualQty: 'Số lượng tồn (thực tế kiểm kê)',
  uom: 'ĐVT',
  cardDate: 'Ngày lập thẻ',
  description: 'Diễn giải',
  descriptionPlaceholder: 'Nhập diễn giải',
  sectionGeneral: 'Thông tin chung',
  sectionLines: 'Bảng chi tiết',
  preview: 'Xem văn bản',
  print: 'In',
  edit: 'Chỉnh sửa',
  cutoffFrom: 'Thời điểm kiểm kê từ',
  cutoffTo: 'Thời điểm kiểm kê đến',
  deleteTitle: 'Xác nhận xóa',
  deleteConfirm: 'Bạn có chắc chắn muốn xóa thẻ kiểm kê này?',
  bulkDeleteConfirm: 'Bạn có chắc chắn muốn xóa {count} thẻ kiểm kê?',
  deleteSuccess: 'Đã xóa thẻ kiểm kê.',
  saveSuccess: 'Đã lưu thẻ kiểm kê.',
  saveAndSubmit: 'Lưu và gửi duyệt',
  submitSuccess: 'Đã gửi duyệt thẻ kiểm kê.',
  saveAndSubmitSuccess: 'Đã lưu và gửi duyệt thẻ kiểm kê.',
  saveAndApproveExternalSuccess: 'Đã lưu và gửi duyệt thẻ kiểm kê (trình duyệt bên ngoài hệ thống).',
  approveSuccess: 'Đã ký số và phê duyệt thành công.',
  rejectSuccess: 'Đã từ chối thẻ kiểm kê.',
  cancelSuccess: 'Đã hủy thẻ kiểm kê.',
  noLotStock: 'Vị trí kho đang chọn không có hàng tồn. Vui lòng chọn lại Ngăn / Lô / Đơn giá.',
  selectPriceFirst: 'Chọn Ngăn và Đơn giá để hiển thị hàng tồn.',
  // Placeholder các ô cascade Điểm kho → Nhà kho → Ngăn → Lô → Đơn giá
  selectSite: '— Chọn điểm kho —',
  selectSiteFirst: 'Chọn điểm kho',
  selectBuilding: '— Chọn nhà kho —',
  selectBuildingFirst: 'Chọn Nhà kho trước',
  selectCompartment: '— Chọn ngăn —',
  selectCompartmentFirst: 'Chọn Nhà kho trước',
  selectWholeCompartment: '— Cả ngăn —',
  selectLotFirst: 'Chọn Ngăn trước',
  selectUnitPrice: '— Chọn đơn giá —',
  noUnitPrice: 'Không có đơn giá đang tồn',
  lineActualRequired: 'Vui lòng nhập Số lượng tồn (thực tế kiểm kê) cho dòng {index}.',
  lineActualNegative: 'Số lượng tồn (thực tế kiểm kê) không được là số âm (dòng {index}).',
  savedPriceGone: 'Đơn giá {price} đã lưu hiện không còn hàng tồn tại vị trí kho này — đã chuyển sang đơn giá đang tồn, vui lòng kiểm tra lại.',
  // Popup "Hình thức trình ký" — the-kiem-ke.md §"Popup luồng duyệt" + prototype `qlnk-approval-common.js`.
  // Viết riêng ở đây vì khóa `qualityWorkflow.submit.*` trong `vi.json` còn được module quality và
  // bin-card dùng chung, đổi nhãn ở đó sẽ đổi luôn các màn kia.
  submitTitle: 'Hình thức trình ký',
  submitMode: 'Hình thức trình ký',
  submitInternal: 'Trình duyệt trong hệ thống',
  submitExternal: 'Trình duyệt bên ngoài',
  submitDocNoPlaceholder: 'Nhập số văn bản',
  submitUpload: 'Tải lên',
  submitUploadHint: 'Tải lên văn bản phê duyệt',
} as const;
