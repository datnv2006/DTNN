import type { StatusType } from '@cdtnn-core/ui';
import { QUALITY_APPROVAL_STATUS_LABELS } from '../../shared/constants/quality-common.const';
import type { QualityApprovalStatus, QualityOption } from '../../shared/dto/quality-common.dto';
import type { MaintenanceRecord, MaintenanceTabKey } from '../dto/maintenance.dto';

export const MAINTENANCE_REQUEST_ID = {
  SEARCH: 'QUALITY_MAINTENANCE_SEARCH',
  BY_ID: 'QUALITY_MAINTENANCE_BY_ID',
  CREATE: 'QUALITY_MAINTENANCE_CREATE',
  UPDATE: 'QUALITY_MAINTENANCE_UPDATE',
  DELETE: 'QUALITY_MAINTENANCE_DELETE',
  SERVICE_LOGS: 'QUALITY_MAINTENANCE_SERVICE_LOGS',
  WARRANTY_LOGS: 'QUALITY_MAINTENANCE_WARRANTY_LOGS',
  SUBMIT: 'QUALITY_MAINTENANCE_SUBMIT',
  APPROVE: 'QUALITY_MAINTENANCE_APPROVE',
  REJECT: 'QUALITY_MAINTENANCE_REJECT',
  EXPORT: 'QUALITY_MAINTENANCE_EXPORT',
  WAREHOUSE_DETAIL: 'QUALITY_MAINTENANCE_WAREHOUSE_DETAIL',
  WARRANTY_STATISTICS: 'QUALITY_MAINTENANCE_WARRANTY_STATISTICS',
  WARRANTY_TAB_COUNTS: 'QUALITY_MAINTENANCE_WARRANTY_TAB_COUNTS',
  DISTINCT_PROVIDERS: 'QUALITY_MAINTENANCE_DISTINCT_PROVIDERS',
  WARRANTY_CONTRACTS: 'QUALITY_MAINTENANCE_WARRANTY_CONTRACTS',
  WARRANTY_STOCK: 'QUALITY_MAINTENANCE_WARRANTY_STOCK',
  ATTACHMENTS: 'QUALITY_MAINTENANCE_ATTACHMENTS',
  UPLOAD_ATTACHMENT: 'QUALITY_MAINTENANCE_UPLOAD_ATTACHMENT',
  UPLOAD_APPROVAL: 'QUALITY_MAINTENANCE_UPLOAD_APPROVAL',
  DELETE_ATTACHMENT: 'QUALITY_MAINTENANCE_DELETE_ATTACHMENT',
} as const;

export const MAINTENANCE_MAX_LENGTH = {
  docNo: 50,
  dispatchNo: 50,
  equipmentCode: 50,
  /** Số serial lô / tổng — md bao-hanh-vt-tb.md dòng 83: tối đa 100 ký tự (cột DB nới 50→100 ở migrate-261029). */
  serialNo: 100,
  /** Tên bộ phận · Số serial bộ phận — md dòng 94-95: tối đa 100 ký tự. */
  partName: 100,
  partSerialNo: 100,
  /** Số văn bản phê duyệt bên ngoài — md dòng 135: tối đa 100 ký tự (cột DB nới 50→100 ở migrate-261029). */
  extApprovalNo: 100,
  org: 255,
  address: 500,
  text: 1000,
  search: 500,
} as const;

/** `EQUIPMENT_MAINTENANCE.SERVICE_TYPE` — trục tách 2 nghiệp vụ dùng chung một bảng. */
export const MAINTENANCE_SERVICE_TYPE = {
  WARRANTY: 'WARRANTY',
  MAINTENANCE: 'MAINTENANCE',
} as const;

/**
 * Cấu hình 3 tab nội dung — bám `TAB_CONFIG` của prototype
 * (`QL-chat-luong/Quan-ly-bao-hanh-bao-duong/script.js:15`).
 *
 * `readOnly: true` ở tab Tra cứu là CÓ CHỦ Ý: tab đó chỉ tìm kiếm, không Thêm mới/Sửa/Xóa và dòng
 * không mở chi tiết. Bật nhầm sẽ cho người dùng sửa dữ liệu ở màn vốn chỉ để tra.
 */
export interface MaintenanceTabConfig {
  key: MaintenanceTabKey;
  label: string;
  listTitle: string;
  quickPlaceholder: string;
  /** Nhãn ô lọc khoảng ngày — mỗi tab lọc theo một trường ngày khác nhau. */
  dateLabel: string;
  dateField: keyof MaintenanceRecord;
  /** Giá trị `serviceType` ép vào filter; `null` = không lọc (tab tra cứu xem cả hai). */
  serviceType: string | null;
  readOnly: boolean;
}

/** Số dòng/trang theo prototype (`index.html` #pageSize) và quy-tac-chung.md "Phân trang": 10/20/50 (bỏ 5 — chốt 28/10). */
export const MAINTENANCE_PAGE_SIZE_OPTIONS: QualityOption<number>[] = [10, 20, 50].map((value) => ({
  value,
  label: String(value),
}));

export const MAINTENANCE_TABS: readonly MaintenanceTabConfig[] = [
  {
    key: 'bao-hanh',
    label: 'Bảo hành vật tư thiết bị',
    listTitle: 'Danh sách bảo hành vật tư thiết bị',
    quickPlaceholder: 'Tìm theo tên/mã vật tư, thiết bị',
    dateLabel: 'Ngày bắt đầu bảo hành',
    dateField: 'warrantyStartDate',
    serviceType: MAINTENANCE_SERVICE_TYPE.WARRANTY,
    readOnly: false,
  },
  // Tab "Bảo dưỡng vật tư thiết bị" (`bao-duong`) ĐÃ BỎ khỏi thanh tab: tài liệu đã bị loại bỏ 20/10,
  // chỉ còn 1 tab Bảo hành vật tư thiết bị. Giữ cấu hình để khi cần thì mở lại.

  // Tab "Tra cứu thông tin BH" (`tra-cuu-bh`) ĐÃ BỎ khỏi thanh tab: đặc tả BA 30/09
  // (`5-Quan-ly-bh-bd/0-Tong-quan.md`) và prototype chỉ còn 2 tab. Component `warranty-lookup`
  // vẫn giữ nguyên trong code — cần mở lại thì thêm cấu hình tab ở đây.
];

export function maintenanceTab(key: MaintenanceTabKey): MaintenanceTabConfig {
  return MAINTENANCE_TABS.find((tab) => tab.key === key) ?? MAINTENANCE_TABS[0];
}

/**
 * Trạng thái bảo hành 4 mức (`WARRANTY_STATE`) — database-design.md B9a, khớp
 * `com.fis.quality.model.WarrantyState` của backend.
 */
export const MAINTENANCE_WARRANTY_STATE = {
  NOT_STARTED: 'NOT_STARTED',
  ACTIVE: 'ACTIVE',
  NEAR_EXPIRY: 'NEAR_EXPIRY',
  EXPIRED: 'EXPIRED',
} as const;

export const MAINTENANCE_WARRANTY_STATE_OPTIONS: QualityOption[] = [
  { value: MAINTENANCE_WARRANTY_STATE.NOT_STARTED, label: 'Chưa đến hạn bảo hành' },
  { value: MAINTENANCE_WARRANTY_STATE.ACTIVE, label: 'Đang bảo hành' },
  { value: MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY, label: 'Sắp hết hạn' },
  { value: MAINTENANCE_WARRANTY_STATE.EXPIRED, label: 'Quá hạn' },
];

/** Loại bảo hành "Bảo hành theo HĐ" — chọn thì Đơn vị + Địa chỉ bảo hành tự điền theo Bên B và khóa. */
export const WARRANTY_TYPE_CONTRACT = 'THEO_HD';

/**
 * Loại bảo hành (`WARRANTY_TYPE`). Đặc tả 30/09 lấy từ danh mục dùng chung `WARRANTY` (có "Bảo hành
 * theo HĐ" mã `THEO_HD`) — danh mục đó CHƯA có trên DEV nên tạm dùng danh sách này (md cũng nói "có
 * dự phòng nội bộ"). Giữ mã cũ PERIODIC/INCIDENT/REPAIR để không lệch dữ liệu đã lưu.
 */
export const MAINTENANCE_WARRANTY_TYPE_OPTIONS: QualityOption[] = [
  { value: 'PERIODIC', label: 'Bảo hành định kỳ' },
  { value: 'INCIDENT', label: 'Bảo hành sự cố' },
  { value: 'REPAIR', label: 'Sửa chữa' },
  { value: WARRANTY_TYPE_CONTRACT, label: 'Bảo hành theo HĐ' },
];

/**
 * Loại bảo dưỡng (`MAINTENANCE_TYPE`). Đặc tả 30/09 tab Bảo dưỡng: danh mục MAINTENANCE
 * gồm Bảo dưỡng định kỳ · Bảo dưỡng đột xuất · Sửa chữa · Bảo hành theo hợp đồng · Bảo hành sự cố.
 */
export const MAINTENANCE_OPERATION_TYPE_OPTIONS: QualityOption[] = [
  { value: 'PERIODIC', label: 'Bảo dưỡng định kỳ' },
  { value: 'INCIDENT', label: 'Bảo dưỡng đột xuất' },
  { value: 'REPAIR', label: 'Sửa chữa' },
  { value: WARRANTY_TYPE_CONTRACT, label: 'Bảo hành theo hợp đồng' },
  { value: 'INCIDENT_WARRANTY', label: 'Bảo hành sự cố' },
];

/** Còn ≤ 60 ngày là "Sắp hết hạn" — cùng ngưỡng với backend. */
export const WARRANTY_NEAR_EXPIRY_DAYS = 60;

/** Trạng thái phiếu (`APPROVAL_STATUS`) của hồ sơ bảo hành / bảo dưỡng. */
export const MAINTENANCE_STATUS = {
  DRAFT: 'DuThao',
  PENDING: 'ChoDuyet',
  APPROVED: 'DaDuyet',
  REJECTED: 'TuChoi',
  // Không có 'DaHuy': Bảo hành/Bảo dưỡng không có Hủy văn bản (bao-hanh-vt-tb.md 01/10) —
  // hồ sơ sai xử lý bằng Từ chối (Chờ duyệt) hoặc Xóa (Dự thảo).
} as const satisfies Record<string, QualityApprovalStatus>;

export const MAINTENANCE_APPROVAL_STATUS_OPTIONS: QualityOption[] = Object.values(MAINTENANCE_STATUS).map((value) => ({
  value,
  label: QUALITY_APPROVAL_STATUS_LABELS[value],
}));

/** Hồ sơ cũ chưa có trạng thái coi như Dự thảo — khớp backend. */
const statusOf = (status?: string | null): string => status || MAINTENANCE_STATUS.DRAFT;

/**
 * Chỉ Dự thảo mới sửa / gửi duyệt được. Đặc tả `1-Man-hinh-chinh.md` (bảng nút theo trạng thái):
 * hồ sơ Từ chối chỉ còn nút Nhật ký bảo hành — không sửa, không gửi duyệt lại.
 */
export function canEditMaintenance(status?: string | null): boolean {
  return statusOf(status) === MAINTENANCE_STATUS.DRAFT;
}

export function canDeleteMaintenance(status?: string | null): boolean {
  return statusOf(status) === MAINTENANCE_STATUS.DRAFT;
}

export function canSubmitMaintenance(status?: string | null): boolean {
  return canEditMaintenance(status);
}

export function isPendingMaintenance(status?: string | null): boolean {
  return statusOf(status) === MAINTENANCE_STATUS.PENDING;
}

/**
 * Cộng tháng giống `LocalDate.plusMonths` của backend: ngày 31/01 + 1 tháng = 28(29)/02, không tràn
 * sang tháng 3 như `Date.setMonth`.
 */
export function addMonths(date: Date, months: number): Date {
  const result = new Date(date.getFullYear(), date.getMonth() + months, 1);
  const lastDay = new Date(result.getFullYear(), result.getMonth() + 1, 0).getDate();
  result.setDate(Math.min(date.getDate(), lastDay));
  return result;
}

const startOfDay = (value: Date): Date => new Date(value.getFullYear(), value.getMonth(), value.getDate());

/** "Đến ngày" trước "Từ ngày" (so theo ngày, bỏ giờ). Thiếu một trong hai ô thì không tính là lệch. */
export function isReversedDateRange(from?: Date | null, to?: Date | null): boolean {
  return !!from && !!to && startOfDay(to).getTime() < startOfDay(from).getTime();
}

const parseApiDate = (value?: string | null): Date | null => {
  if (!value) {
    return null;
  }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? null : startOfDay(parsed);
};

/**
 * Số ngày còn lại của bảo hành, tính từ hôm nay.
 *
 * Tính ở FE vì đây là giá trị **thay đổi theo ngày xem**: lưu xuống DB thì hôm sau đã sai.
 * Trả `null` khi chưa có ngày hết hạn — cột hiển thị dấu gạch thay vì số 0 gây hiểu nhầm.
 */
export function warrantyDaysLeft(warrantyEndDate?: string | null, today = new Date()): number | null {
  const end = parseApiDate(warrantyEndDate);
  if (!end) {
    return null;
  }
  return Math.round((end.getTime() - startOfDay(today).getTime()) / 86_400_000);
}

/** Trạng thái bảo hành theo ngày xem — cùng quy tắc `WarrantyState.derive` của backend. */
export function deriveWarrantyState(
  warrantyStartDate?: string | null,
  warrantyEndDate?: string | null,
  today = new Date(),
): string | null {
  const start = parseApiDate(warrantyStartDate);
  if (start && start.getTime() > startOfDay(today).getTime()) {
    return MAINTENANCE_WARRANTY_STATE.NOT_STARTED;
  }
  const daysLeft = warrantyDaysLeft(warrantyEndDate, today);
  if (daysLeft == null) {
    return null;
  }
  if (daysLeft < 0) {
    return MAINTENANCE_WARRANTY_STATE.EXPIRED;
  }
  return daysLeft <= WARRANTY_NEAR_EXPIRY_DAYS
    ? MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY
    : MAINTENANCE_WARRANTY_STATE.ACTIVE;
}

export function getWarrantyStateLabel(value?: string | null): string {
  return MAINTENANCE_WARRANTY_STATE_OPTIONS.find((o) => o.value === value)?.label ?? (value ?? '');
}

export function getWarrantyTypeLabel(value?: string | null): string {
  return MAINTENANCE_WARRANTY_TYPE_OPTIONS.find((o) => o.value === value)?.label ?? (value ?? '');
}

export function getMaintenanceOperationTypeLabel(value?: string | null): string {
  return MAINTENANCE_OPERATION_TYPE_OPTIONS.find((o) => o.value === value)?.label ?? (value ?? '');
}

/**
 * Trạng thái bảo dưỡng theo Ngày BD kế tiếp:
 * - < hôm nay: Quá hạn bảo dưỡng (danger)
 * - trong 30 ngày: Sắp đến hạn bảo dưỡng (warn)
 * - xa hơn: Chưa đến hạn (active)
 */
export function maintenanceScheduleStatus(
  nextMaintenanceDate?: string | null,
  today = new Date(),
): { labelKey: string; status: StatusType } {
  const next = parseApiDate(nextMaintenanceDate);
  if (!next) {
    return { labelKey: '', status: 'disabled' };
  }
  const days = Math.round((next.getTime() - startOfDay(today).getTime()) / 86_400_000);
  if (days < 0) {
    return { labelKey: 'qualityMaintenance.scheduleStatus.overdue', status: 'danger' };
  }
  if (days <= 30) {
    return { labelKey: 'qualityMaintenance.scheduleStatus.upcoming', status: 'blue' };
  }
  return { labelKey: 'qualityMaintenance.scheduleStatus.notDue', status: 'active' };
}

export function warrantyStateBadge(value?: string | null): StatusType {
  switch (value) {
    case MAINTENANCE_WARRANTY_STATE.ACTIVE:
      return 'active';
    // Mentor 2026-09-14: không tự đặt CSS màu — dùng đúng bộ màu của `cmmStatusBadge`.
    case MAINTENANCE_WARRANTY_STATE.NEAR_EXPIRY:
      return 'blue';
    case MAINTENANCE_WARRANTY_STATE.EXPIRED:
      return 'danger';
    default:
      return 'disabled';
  }
}

/**
 * Trạng thái bảo hành 2 mức của tab Bảo hành (đặc tả 30/09): **Còn bảo hành** / **Hết hạn bảo hành**.
 * Backend vẫn tính 4 mức (tab Tra cứu BH dùng) — ở đây gộp: mọi mức trừ Quá hạn là "Còn".
 * `null` = chưa đủ ngày để kết luận.
 */
export function warrantyCoverage(state?: string | null): 'ACTIVE' | 'EXPIRED' | null {
  if (!state) {
    return null;
  }
  return state === MAINTENANCE_WARRANTY_STATE.EXPIRED ? 'EXPIRED' : 'ACTIVE';
}

export function warrantyCoverageLabel(state?: string | null): string {
  const coverage = warrantyCoverage(state);
  if (coverage == null) {
    return '';
  }
  return coverage === 'EXPIRED' ? 'Hết hạn bảo hành' : 'Còn bảo hành';
}

export function warrantyCoverageBadge(state?: string | null): StatusType {
  const coverage = warrantyCoverage(state);
  if (coverage == null) {
    return 'disabled';
  }
  return coverage === 'EXPIRED' ? 'danger' : 'active';
}

/**
 * Nhãn trạng thái bảo hành trong PANEL "Thông tin bảo hành" (đặc tả: Còn bảo hành xanh kèm ✓, Hết hạn bảo hành
 * xám kèm ✕). Cột danh sách vẫn dùng {@link warrantyCoverageLabel} / {@link warrantyCoverageBadge} (xanh / đỏ, không icon).
 */
export function warrantyCoveragePanelLabel(state?: string | null): string {
  const label = warrantyCoverageLabel(state);
  if (!label) {
    return '';
  }
  return `${warrantyCoverage(state) === 'EXPIRED' ? '✕' : '✓'} ${label}`;
}

export function warrantyCoveragePanelBadge(state?: string | null): StatusType {
  const coverage = warrantyCoverage(state);
  return coverage == null || coverage === 'EXPIRED' ? 'disabled' : 'active';
}

/** Tên hàng hiển thị tab Bảo hành: `Tên hàng - năm sản xuất - xuất xứ` (bỏ phần trống). */
export function warrantyGoodsTitle(record: Pick<MaintenanceRecord, 'goodsName' | 'manufactureYear' | 'origin'>): string {
  return [record.goodsName, record.manufactureYear, record.origin]
    .map((part) => (part == null ? '' : String(part).trim()))
    .filter((part) => part.length)
    .join(' - ');
}

/** `DOCUMENT_LINK.OBJECT_TYPE` của hồ sơ bảo hành / phiếu bảo dưỡng. */
export const MAINTENANCE_OBJECT_TYPE = 'EQUIPMENT_MAINTENANCE';
/** `DOCUMENT_LINK.LINK_ROLE` của Khung 3 "File tài liệu đính kèm". */
export const MAINTENANCE_ATTACHMENT_ROLE = 'ATTACHMENT';
/** `DOCUMENT_LINK.LINK_ROLE` của văn bản phê duyệt BÊN NGOÀI (Gửi duyệt bên ngoài → tải lên văn bản đã ký). */
export const MAINTENANCE_APPROVAL_ROLE = 'SIGNED_DOC';
/** Đặc tả 30/09: mỗi dòng 1 tệp PDF/JPG/PNG, tối đa 20MB. */
export const MAINTENANCE_ATTACHMENT_EXTENSIONS = ['pdf', 'jpg', 'jpeg', 'png'] as const;
export const MAINTENANCE_ATTACHMENT_MAX_BYTES = 20 * 1024 * 1024;
