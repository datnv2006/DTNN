import { APPROVAL_STATUS, VOUCHER_DIRECTION } from '../../shared/constants/storage.const';
import type { BinCardOption } from '../dto/bin-card-common.dto';
import type { BinCardDirection } from '../dto/bin-card.dto';

/**
 * Endpoint Thẻ kho (`inventory-service` → `BinCardController`, route gateway `/inventory/**`).
 *
 * Chuyển từ `inout-service` (`/inout/**`) sang `inventory-service` 2026-09-29 — cùng lúc
 * `inout-service` đổi tên `config-engine-service`, `control-quality` đổi tên `inventory-service`.
 * Upload văn bản phê duyệt đi theo sang `DocumentController` của inventory-service vì
 * `DOCUMENT_LINK` được ghi ở chính service xử lý trình duyệt.
 *
 * Khai TẠI CHỖ thay vì thêm vào `core/api.dtnn.const.ts` (file dùng chung toàn app).
 */
const INVENTORY_API = '/inventory/api';

export const BIN_CARD_API = {
  search: `${INVENTORY_API}/bin-card/search`,
  byId: `${INVENTORY_API}/bin-card/{id}`,
  update: `${INVENTORY_API}/bin-card/update`,
  export: `${INVENTORY_API}/bin-card/export`,
  /** Tổng hợp thẻ — sinh thẻ Dự thảo cho Phiếu nhập kho Đã duyệt chưa có thẻ còn hiệu lực (the-kho.md §Mục đích). */
  summarize: `${INVENTORY_API}/bin-card/summarize?goodsCategoryId={goodsCategoryId}`,
  /** Mã QHNS + Thủ kho của Ngăn/Lô — bản in khi thẻ chưa lưu. */
  printInfo: `${INVENTORY_API}/bin-card/print-info?warehouseId={warehouseId}`,
  /** Văn bản S21-H (PDF): bản đã lưu lúc gửi duyệt, chưa có thì sinh từ dữ liệu hiện tại. */
  render: `${INVENTORY_API}/bin-card/{id}/render`,
  submit: `${INVENTORY_API}/bin-card/{id}/submit`,
  approve: `${INVENTORY_API}/bin-card/{id}/approve`,
  reject: `${INVENTORY_API}/bin-card/{id}/reject`,
  cancel: `${INVENTORY_API}/bin-card/{id}/cancel`,
  /** Upload văn bản phê duyệt (trình duyệt bên ngoài) — `DocumentController` của inventory-service. */
  documentUpload: `${INVENTORY_API}/documents/upload`,
} as const;

export const BIN_CARD_REQUEST_ID = {
  SEARCH: 'BIN_CARD_SEARCH',
  BY_ID: 'BIN_CARD_BY_ID',
  UPDATE: 'BIN_CARD_UPDATE',
  EXPORT: 'BIN_CARD_EXPORT',
  SUMMARIZE: 'BIN_CARD_SUMMARIZE',
  PRINT_INFO: 'BIN_CARD_PRINT_INFO',
  RENDER: 'BIN_CARD_RENDER',
  UOM: 'BIN_CARD_UOM',
  SUBMIT: 'BIN_CARD_SUBMIT',
  APPROVE: 'BIN_CARD_APPROVE',
  REJECT: 'BIN_CARD_REJECT',
  CANCEL: 'BIN_CARD_CANCEL',
  UPLOAD_DOCUMENT: 'BIN_CARD_UPLOAD_DOCUMENT',
} as const;

/** AP_DOMAIN TYPE của ĐVT (`STOCK_LEDGER.UOM` / `DOC_LINE.UOM` tham chiếu mềm theo mã). */
export const BIN_CARD_UOM_TYPE = 'UOM';

export const BIN_CARD_MAX_LENGTH = {
  search: 200,
  goodsName: 255,
  voucherNo: 50,
  description: 10000,
} as const;

/** Loại phiếu — giá trị là `STOCK_VOUCHER.DIRECTION`. */
export const BIN_CARD_DIRECTION_OPTIONS: BinCardOption<BinCardDirection>[] = [
  { value: VOUCHER_DIRECTION.IMPORT, label: 'Nhập' },
  { value: VOUCHER_DIRECTION.EXPORT, label: 'Xuất' },
];

export const directionLabel = (value?: string | null): string =>
  BIN_CARD_DIRECTION_OPTIONS.find((option) => option.value === value)?.label ?? '';

/**
 * Thao tác theo trạng thái (state machine `StockCardWorkflowSupport`, dùng chung với Thẻ kiểm kê):
 * DuThao --submit--> ChoDuyet --approve/reject--> DaDuyet/TuChoi; DaDuyet --cancel--> DaHuy.
 * Gom vào đây, không rải if theo trạng thái ở template.
 */
export const BIN_CARD_PERMISSION = {
  canEdit: (status?: string | null) => (status ?? APPROVAL_STATUS.DRAFT) === APPROVAL_STATUS.DRAFT,
  canSubmit: (status?: string | null) => (status ?? APPROVAL_STATUS.DRAFT) === APPROVAL_STATUS.DRAFT,
  isPending: (status?: string | null) => status === APPROVAL_STATUS.PENDING,
  /** Hủy: Đã duyệt và chỉ người đã Phê duyệt gần nhất (`cancellable` do BE tính; thiếu cờ thì không chặn). */
  canCancel: (status?: string | null, cancellable?: boolean | null) =>
    status === APPROVAL_STATUS.APPROVED && cancellable !== false,
} as const;

/**
 * Nhãn màn — viết thẳng tiếng Việt như Thẻ kiểm kê, không thêm khóa vào `public/translate/vi.json`
 * (file dùng chung).
 */
export const BIN_CARD_LABEL = {
  title: 'Sổ kho/Thẻ kho',
  listTitle: 'Danh sách Sổ kho/Thẻ kho',
  /** Tiêu đề màn theo key route (`data.flow`). */
  listTitleByFlow: {
    BULK: 'Sổ kho/Thẻ kho - Lương thực, Muối',
    EQUIPMENT: 'Sổ kho/Thẻ kho - Vật tư',
  },
  addTitle: 'Tạo mới Sổ kho/Thẻ kho',
  quickPlaceholder: 'Tìm kiếm tên hàng, số phiếu',
  goodsNamePlaceholder: 'Nhập tên hàng',
  voucherNoPlaceholder: 'Nhập số phiếu',
  showAdvanced: 'Lọc nâng cao',
  hideAdvanced: 'Ẩn lọc nâng cao',
  goodsCategory: 'Loại hàng',
  goodsName: 'Tên hàng',
  goodsCode: 'Mã số',
  uom: 'ĐVT',
  unitPrice: 'Đơn giá',
  contractNo: 'Số hợp đồng',
  contractDate: 'Ngày hợp đồng',
  branch: 'Chi cục',
  site: 'Điểm kho',
  building: 'Nhà kho',
  compartment: 'Ngăn',
  lot: 'Lô',
  location: 'Đơn vị/vị trí lưu kho',
  locationPlaceholder: '-- Chọn điểm kho / nhà kho / ngăn-lô --',
  cardDate: 'Ngày lập thẻ',
  voucherDirection: 'Loại phiếu',
  voucherNo: 'Số phiếu',
  voucherDate: 'Ngày lập phiếu',
  voucherIoDate: 'Ngày nhập/xuất',
  qty: 'Số lượng nhập/xuất',
  lineQty: 'Số lượng',
  stockQty: 'Tồn',
  description: 'Diễn giải',
  descriptionPlaceholder: 'Nhập diễn giải',
  sectionGeneral: 'Thông tin chung',
  sectionLines: 'Bảng chi tiết',
  preview: 'Xem văn bản',
  print: 'In',
  edit: 'Chỉnh sửa',
  cardDateFrom: 'Ngày lập thẻ từ',
  cardDateTo: 'Ngày lập thẻ đến',
  autoCreateNote:
    'Sổ kho/Thẻ kho do hệ thống tự động tạo khi phiếu nhập kho/phiếu xuất kho chuyển sang trạng thái “Đã duyệt”; người dùng chỉ chỉnh sửa, không tạo mới.',
  summarize: 'Tổng hợp thẻ',
  summarizeNone: 'Không có phiếu nào cần tổng hợp — mọi phiếu đã duyệt đều đã có thẻ.',
  summarizeCreated: (count: number, voucherNos: string) =>
    `Đã tổng hợp ${count} thẻ ở trạng thái Dự thảo: ${voucherNos}`,
  summarizeSkipped: (count: number, details: string) => `Bỏ qua ${count} phiếu. ${details}`,
  saveSuccess: 'Đã lưu thẻ kho.',
  saveAndSubmit: 'Lưu và gửi duyệt',
  submitSuccess: 'Đã gửi duyệt thẻ kho.',
  saveAndSubmitSuccess: 'Đã lưu và gửi duyệt thẻ kho.',
  saveAndApproveExternalSuccess: 'Đã lưu và phê duyệt thẻ kho (trình duyệt bên ngoài hệ thống).',
  approveSuccess: 'Đã ký số và phê duyệt thành công.',
  rejectSuccess: 'Đã từ chối thẻ kho.',
  cancelSuccess: 'Đã hủy thẻ kho.',
  // Popup "Hình thức trình ký" — the-kho.md §"Popup luồng duyệt" + prototype `qlnk-approval-common.js`.
  // Viết riêng ở đây vì khóa `qualityWorkflow.submit.*` trong `vi.json` còn được module quality và
  // stock-card dùng chung, đổi nhãn ở đó sẽ đổi luôn các màn kia.
  submitTitle: 'Hình thức trình ký',
  submitMode: 'Hình thức trình ký',
  submitInternal: 'Trình duyệt trong hệ thống',
  submitExternal: 'Trình duyệt bên ngoài',
  submitDocNoPlaceholder: 'Nhập số văn bản',
  submitUpload: 'Tải lên',
  submitUploadHint: 'Tải lên văn bản phê duyệt',
} as const;
