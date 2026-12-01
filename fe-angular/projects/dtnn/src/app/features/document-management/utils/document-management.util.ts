import {
  DOCUMENT_MANAGEMENT_EXEC_STATUS,
  DOCUMENT_MANAGEMENT_SOURCE,
  DOCUMENT_MANAGEMENT_STATUS,
  DOCUMENT_MANAGEMENT_STATUS_META,
  type DocumentManagementBadge,
  type DocumentManagementOption,
  type NhapXuat,
} from '../constants/document-management.const';
import type { DocumentManagement } from '../dto/document-management.dto';

/** Số văn bản hiển thị: `DOC_NO` của quyết định nhập, `DECISION_NO` của quyết định xuất (BE đã chọn đúng khoá). */
export const documentNoOf = (item: Pick<DocumentManagement, 'documentNo'>): string => item.documentNo ?? '';

/** Lý do chỉ hiện với Từ chối / Hủy. */
export const lyDoOf = (item: Pick<DocumentManagement, 'trangThai' | 'lyDo'>): string =>
  item.trangThai === DOCUMENT_MANAGEMENT_STATUS.TU_CHOI || item.trangThai === DOCUMENT_MANAGEMENT_STATUS.DA_HUY
    ? (item.lyDo ?? '')
    : '';

/**
 * Hiện nút Sửa / Xóa trên dòng: văn bản lập tại hệ này, còn Dự thảo và chưa thực hiện. Đây chỉ là gợi ý giao diện — BE
 * (`updateMinutes` / `deleteMinutes`) vẫn kiểm lại luật theo cấu hình chứng từ.
 */
/**
 * Mã trạng thái duyệt không thuộc 5 mã cố định (vd Hết hiệu lực) không có trong bảng meta: huy hiệu xám, nhãn lấy theo tên
 * danh mục, thiếu tên thì hiện chính mã — không bao giờ để lỗi tra bảng làm vỡ danh sách.
 */
export const statusBadgeOf = (code: string): DocumentManagementBadge =>
  (DOCUMENT_MANAGEMENT_STATUS_META as Record<string, { badge: DocumentManagementBadge } | undefined>)[code]?.badge ??
  'disabled';

/** Khoá i18n của trạng thái cố định; mã khác trả `null` để người gọi dùng tên danh mục. */
export const statusLabelKeyOf = (code: string): string | null =>
  (DOCUMENT_MANAGEMENT_STATUS_META as Record<string, { labelKey: string } | undefined>)[code]?.labelKey ?? null;

export const canEditDocumentManagement = (
  item: Pick<DocumentManagement, 'source' | 'trangThai' | 'trangThaiThucHien'> | null | undefined,
): boolean =>
  !!item &&
  item.source === DOCUMENT_MANAGEMENT_SOURCE.SOAN_THAO &&
  item.trangThai === DOCUMENT_MANAGEMENT_STATUS.DU_THAO &&
  item.trangThaiThucHien === DOCUMENT_MANAGEMENT_EXEC_STATUS.CHUA;

/**
 * Bổ sung giá trị hiện có vào danh sách chọn nếu danh mục không còn chứa nó — bản ghi cũ mang giá trị ngoài danh mục hiện
 * hành (mã ngừng dùng) vẫn hiển thị đúng, không bị mất dữ liệu.
 */
export const withCurrentOption = (
  options: DocumentManagementOption[],
  current?: string | null,
): DocumentManagementOption[] =>
  current && !options.some((o) => o.value === current) ? [...options, { label: current, value: current }] : options;

/** Chiều Nhập/Xuất của bộ hình thức đã nạp (khoá `methodKey`); hình thức tự khai theo mã menu nhập/xuất. */
export type MethodDirection = 'IMPORT' | 'EXPORT';

export const directionOfNhapXuat = (nx: NhapXuat): MethodDirection => (nx === 'xuat' ? 'EXPORT' : 'IMPORT');

/** Khoá bảng Hình thức đã nạp: một bộ cho mỗi (chiều × loại hàng). */
export const methodKey = (direction: MethodDirection, category: string): string => `${direction}|${category}`;

/**
 * Hình thức khả dụng từ bảng đã nạp: chọn Loại hàng thì chỉ bộ của loại hàng đó (mỗi loại hàng một bộ — Vật tư ít hơn
 * Lương thực/Muối); chưa chọn Loại hàng hoặc Nhập/Xuất thì gộp các bộ phù hợp, khử trùng theo mã.
 */
export const hinhThucOptionsOf = (
  methods: Readonly<Record<string, DocumentManagementOption[]>>,
  nx?: NhapXuat | null,
  loaiHang?: string | null,
): DocumentManagementOption[] => {
  const directions: MethodDirection[] = nx ? [directionOfNhapXuat(nx)] : ['IMPORT', 'EXPORT'];
  const seen = new Set<string>();
  const out: DocumentManagementOption[] = [];
  for (const [key, options] of Object.entries(methods)) {
    const [direction, category] = key.split('|');
    if (!directions.includes(direction as MethodDirection) || (loaiHang && category !== loaiHang)) {
      continue;
    }
    for (const o of options) {
      if (!seen.has(o.value)) {
        seen.add(o.value);
        out.push(o);
      }
    }
  }
  return out;
};

/** Nhãn hiển thị của một mã trong danh sách đã nạp; không tìm thấy (mã ngừng dùng / chưa nạp) thì hiện chính mã. */
export const labelOfOption = (options: readonly DocumentManagementOption[], code?: string | null): string =>
  code ? (options.find((o) => o.value === code)?.label ?? code) : '';

/** `yyyy-MM-dd` → `dd/MM/yyyy`; giá trị lạ trả nguyên. */
export const isoToDmy = (iso?: string | null): string => {
  const parts = String(iso ?? '').split('-');
  return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : (iso ?? '');
};
