import type { QualityOption } from '../../shared/dto/quality-common.dto';
import { QUALITY_CRITERIA_GROUP, QUALITY_PAGE_SIZE_OPTIONS } from '../../shared/constants/quality-common.const';

export const QUALITY_CRITERIA_REQUEST_ID = {
  SEARCH: 'QUALITY_CRITERIA_SEARCH',
  BY_ID: 'QUALITY_CRITERIA_BY_ID',
  CREATE: 'QUALITY_CRITERIA_CREATE',
  UPDATE: 'QUALITY_CRITERIA_UPDATE',
  DELETE: 'QUALITY_CRITERIA_DELETE',
  ITEMS: 'QUALITY_CRITERIA_ITEMS',
  SAVE_ITEMS: 'QUALITY_CRITERIA_SAVE_ITEMS',
  EXPORT: 'QUALITY_CRITERIA_EXPORT',
  IMPORT: 'QUALITY_CRITERIA_IMPORT',
  IMPORT_TEMPLATE: 'QUALITY_CRITERIA_IMPORT_TEMPLATE',
  ATTACHMENTS: 'QUALITY_CRITERIA_ATTACHMENTS',
  UPLOAD_ATTACHMENT: 'QUALITY_CRITERIA_UPLOAD_ATTACHMENT',
  DELETE_ATTACHMENT: 'QUALITY_CRITERIA_DELETE_ATTACHMENT',
} as const;

export const QUALITY_CRITERIA_MAX_LENGTH = {
  criteriaCode: 30,
  criteriaSetName: 255,
  legalDoc: 500,
  note: 1000,
  itemCode: 30,
  itemName: 255,
  requirement: 255,
  uom: 30,
  testMethod: 60,
  sectionTitle: 255,
  attachmentDescription: 500,
  search: 500,
} as const;

/**
 * `OBJECT_TYPE` dùng khi gắn tài liệu đính kèm vào một bộ chỉ tiêu (`DOCUMENT_LINK`).
 *
 * Phải trùng chuỗi này ở mọi nơi đọc/ghi đính kèm của màn — gõ lệch một ký tự thì tài liệu vẫn
 * upload được nhưng lần mở sau khối "Tài liệu đính kèm" trống trơn, không có lỗi nào.
 */
export const QUALITY_CRITERIA_OBJECT_TYPE = 'QUALITY_CRITERIA_SET';

/**
 * Cấu hình khác biệt giữa 2 màn dùng CHUNG bộ component này.
 *
 * Chỉ tiêu chất lượng và Chỉ tiêu kho là cùng một bảng `QUALITY_CRITERIA_SET`, khác nhau đúng ở
 * `criteriaGroup` + vài ô trên form. Gói khác biệt vào một object thay vì nhân bản component: thêm
 * cột hay đổi nhãn chỉ phải sửa một chỗ.
 */
export interface QualityCriteriaScopeConfig {
  /** `true` = màn Chỉ tiêu kho. */
  warehouseScope: boolean;
  /** Khóa i18n tiêu đề màn. */
  titleKey: string;
  /**
   * Nhóm ép vào filter và vào payload khi lưu.
   *
   * Prototype KHÔNG có tab loại hàng trên bảng (chỉ có ô lọc "Loại hàng" trong Lọc nâng cao), khớp
   * với việc `CRITERIA_GROUP` chỉ còn `HANG | KHO` từ 2026-09-12 — loại hàng cụ thể nằm ở
   * `goodsCategoryId`, không lặp ở cột nhóm.
   */
  fixedGroup: string;
  /**
   * `true` = hiện cây Loại hàng → Tên hàng ở khung trái, Thêm mới chỉ bật khi chọn tên hàng cấp cuối, form khoá
   * Mã/Loại hàng/Tên hàng theo node. Màn Yêu cầu về nhà kho bật từ md 12/10; màn Yêu cầu về chất lượng hàng bật từ
   * md 21/10 (`Danh-muc-chi-tieu-chat-luong.md`: "cây Loại hàng (trái) và bảng Danh sách bộ chỉ tiêu (phải)").
   */
  goodsTree: boolean;
  /** Số dòng/trang mặc định; bỏ trống = mặc định chung của phân hệ (10). Cả hai màn: 6 theo md. */
  defaultPageSize?: number;
}

export const CRITERIA_GOODS_SCOPE: QualityCriteriaScopeConfig = {
  warehouseScope: false,
  titleKey: 'qualityCriteria.title',
  fixedGroup: QUALITY_CRITERIA_GROUP.GOODS,
  goodsTree: true,
  defaultPageSize: 6,
};

export const CRITERIA_WAREHOUSE_SCOPE: QualityCriteriaScopeConfig = {
  warehouseScope: true,
  titleKey: 'qualityCriteria.warehouseTitle',
  fixedGroup: QUALITY_CRITERIA_GROUP.WAREHOUSE,
  goodsTree: true,
  defaultPageSize: 6,
};

/** Cỡ trang của màn có mặc định 6 dòng (md Yêu cầu về nhà kho / chất lượng hàng: chọn 6/10/20/50/100). */
export const CRITERIA_WAREHOUSE_PAGE_SIZE_OPTIONS: QualityOption<number>[] = [
  { value: 6, label: '6' },
  ...QUALITY_PAGE_SIZE_OPTIONS,
];

/** Tên file xuất màn Yêu cầu về nhà kho — md: tên danh sách, tiếng Việt không dấu, nối bằng "-". */
export const QUALITY_CRITERIA_WAREHOUSE_EXPORT_FILE = 'Quan-ly-yeu-cau-ve-nha-kho.xlsx';

/** Tên file xuất màn Yêu cầu về chất lượng hàng — md 21/10: `Quan-ly-yeu-cau-ve-chat-luong-hang.xlsx`. */
export const QUALITY_CRITERIA_GOODS_EXPORT_FILE = 'Quan-ly-yeu-cau-ve-chat-luong-hang.xlsx';

/**
 * "Mã bộ chỉ tiêu" hiển thị của một bộ: MÃ HÀNG DTQG của tên hàng cấp cuối (md 12/10 màn kho, md 21/10 màn chất lượng
 * hàng) — `criteriaCode` chỉ là mã nội bộ duy nhất. Bộ cũ chưa gắn hàng rơi về mã nội bộ để ô không trống.
 */
export function criteriaDisplayCode(row: { criteriaCode?: string | null; goodsCode?: string | null }): string {
  return (row.goodsCode ? row.goodsCode : row.criteriaCode) ?? '';
}

/**
 * Ngày hết hiệu lực nhỏ hơn Ngày hiệu lực (so theo NGÀY, bỏ giờ). Thiếu một trong hai ngày thì không so — Ngày hết hiệu
 * lực không bắt buộc (md 21/10: "Để trống = không có ngày hết hiệu lực. Nếu nhập phải ≥ Ngày hiệu lực").
 */
export function isExpiryBeforeEffective(effective?: Date | null, expiry?: Date | null): boolean {
  if (!(effective && expiry)) {
    return false;
  }
  const day = (value: Date): number => new Date(value.getFullYear(), value.getMonth(), value.getDate()).getTime();
  return day(expiry) < day(effective);
}

/**
 * `AP_DOMAIN.TYPE` của 3 danh mục dùng chung mà tài liệu nghiệp vụ chốt làm nguồn cho form
 * (`Danh-muc-chi-tieu-chat-luong.md`: Tỉ lệ tấm ← `TYLETAM`, Điều kiện áp dụng ← `DKAPDUNG`,
 * Loại chỉ tiêu ← Danh mục dùng chung `INDICATOR_TYPE`).
 *
 * `DKAPDUNG` seed ở `category-service/.../db/quality-criteria-goods-seed.sql` (27/10); `TYLETAM` chưa có nên
 * `QualityOptionService.domainOptions()` rơi về hằng `*_OPTIONS` bên dưới — khai trên server là dropdown tự đổ.
 */
export const QUALITY_DOMAIN_TYPE = {
  BROKEN_RATE: 'TYLETAM',
  APPLY_SCOPE: 'DKAPDUNG',
  /**
   * Loại chỉ tiêu của dòng chỉ tiêu con — CẢ HAI màn Chỉ tiêu chất lượng và Chỉ tiêu kho (anh Hà 06/10).
   * Danh mục trên server: CAM_QUAN / KY_THUAT / HOA_LY / VI_SINH / AN_TOAN.
   * `QUALITY_CRITERIA_ITEM.INDICATOR_TYPE` lưu MÃ danh mục này, `SECTION_TITLE` lưu nhãn.
   */
  INDICATOR_TYPE: 'INDICATOR_TYPE',
  /** Đơn vị của dòng chỉ tiêu con (md 21/10: "nguồn Danh mục dùng chung, loại danh mục `UNIT`, bản ghi Hiệu lực"). */
  UNIT: 'UNIT',
  /** Ô lọc Trạng thái (md 21/10: "Lấy từ danh mục dùng chung CATSTATUS"). CODE '1'/'0' khớp cột `STATUS`. */
  CAT_STATUS: 'CATSTATUS',
} as const;

/** Tỉ lệ tấm — đúng 5 mốc của prototype; CHỈ gạo mới có ô này (xem `brokenRateApplies`). */
export const QUALITY_BROKEN_RATE_OPTIONS: QualityOption[] = [
  { value: '5%', label: '5%' },
  { value: '10%', label: '10%' },
  { value: '15%', label: '15%' },
  { value: '20%', label: '20%' },
  { value: '30%', label: '30%' },
];

/**
 * Hình thức bảo quản của Chỉ tiêu kho — lưu nhiều dòng ở `QUALITY_CRITERIA_SET_METHOD`. 7 giá trị cố định của md
 * Danh-muc-chi-tieu-kho.md (12/10). Mã giữ tiếng Việt không dấu cho khớp cách các bảng khác lưu danh mục "mềm" và PHẢI
 * khớp `QualityCriteriaExcelHelper` ở backend (mã lạ bị API từ chối).
 */
export const QUALITY_PRESERVATION_METHOD_OPTIONS: QualityOption[] = [
  { value: 'KinNapN2', label: 'Bảo quản kín, nạp khí N₂' },
  { value: 'ApSuatThap', label: 'Bảo quản trong điều kiện áp suất thấp' },
  { value: 'ThongGioTuNhien', label: 'Bảo quản thông gió tự nhiên' },
  { value: 'HutAmCoHoc', label: 'Bảo quản hút ẩm cơ học' },
  { value: 'BaoQuanLanh', label: 'Bảo quản lạnh' },
  { value: 'KhoKhoThoang', label: 'Kho khô thoáng, kê cách ẩm' },
  { value: 'BaoThungChongGi', label: 'Đóng bao/thùng, phủ chống gỉ' },
];

/**
 * 5 mã của bản trước md 12/10 — KHÔNG còn cho chọn mới, chỉ để nhãn của bộ đã lưu vẫn hiện tiếng Việt thay vì mã thô
 * (backend vẫn nhận các mã này khi sửa bộ cũ).
 */
const QUALITY_PRESERVATION_METHOD_LEGACY_LABELS: Record<string, string> = {
  DoRoi: 'Đổ rời',
  DongBao: 'Đóng bao',
  KinBoSung: 'Kín bổ sung khí N2',
  Thoang: 'Thoáng tự nhiên',
  LanhKho: 'Lạnh khô',
};

/**
 * Loại chỉ tiêu của **Chỉ tiêu chất lượng** khi danh mục dùng chung `INDICATOR_TYPE` lỗi/rỗng — đủ 5 loại
 * của prototype (`DM_DUNG_CHUNG_LOAI_CHI_TIEU`). `value` là MÃ danh mục (cột `INDICATOR_TYPE`), `label` là
 * nhãn (cột `SECTION_TITLE`). Màn nạp danh mục trước, hằng này chỉ là dự phòng.
 */
export const QUALITY_ITEM_SECTION_OPTIONS: QualityOption[] = [
  { value: 'CAM_QUAN', label: 'Cảm quan' },
  { value: 'KY_THUAT', label: 'Kỹ thuật' },
  { value: 'HOA_LY', label: 'Hóa lý' },
  { value: 'VI_SINH', label: 'Vi sinh' },
  { value: 'AN_TOAN', label: 'An toàn' },
  // md 21/10 thêm "Chỉ tiêu độ kín" — danh mục server đã có mã DO_KIN.
  { value: 'DO_KIN', label: 'Độ kín' },
];

/**
 * Loại chỉ tiêu của **Chỉ tiêu kho** khi danh mục dùng chung `INDICATOR_TYPE` lỗi/rỗng — chỉ 2 dòng
 * (Danh-muc-chi-tieu-kho.md: "Loại chỉ tiêu (Có: Cảm quan / Kỹ thuật)"). `value` là MÃ danh mục
 * (cột `INDICATOR_TYPE`), `label` là nhãn (cột `SECTION_TITLE`).
 */
export const QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS: QualityOption[] = [
  { value: 'CAM_QUAN', label: 'Cảm quan' },
  { value: 'KY_THUAT', label: 'Kỹ thuật' },
];

/**
 * Mã Loại chỉ tiêu (`AP_DOMAIN TYPE='INDICATOR_TYPE'`) suy từ nhãn — dòng cũ chưa có `sectionType`.
 * Loại khác (vd "Chỉ tiêu chất lượng" của nhóm cũ) không có mã trong danh mục nên trả `null`, không bịa mã.
 */
export function sectionTypeOf(sectionTitle?: string | null): string | null {
  const title = (sectionTitle ?? '').toLowerCase();
  if (title.includes('cảm quan')) {
    return 'CAM_QUAN';
  }
  if (title.includes('kỹ thuật')) {
    return 'KY_THUAT';
  }
  if (title.includes('hóa lý')) {
    return 'HOA_LY';
  }
  if (title.includes('vi sinh')) {
    return 'VI_SINH';
  }
  if (title.includes('an toàn')) {
    return 'AN_TOAN';
  }
  if (title.includes('độ kín')) {
    return 'DO_KIN';
  }
  return null;
}

/**
 * Mã Loại chỉ tiêu mà popup phải chọn sẵn khi mở Sửa một dòng cũ: ưu tiên `sectionType` đã lưu, không
 * có thì suy từ `sectionTitle` (qua `sectionTypeOf`, rồi khớp nhãn danh mục). Không suy được → `null`.
 */
export function resolveIndicatorTypeCode(
  options: QualityOption<string>[],
  sectionType?: string | null,
  sectionTitle?: string | null,
): string | null {
  const code = (sectionType ?? '').trim();
  if (code) {
    return code;
  }
  const derived = sectionTypeOf(sectionTitle);
  if (derived) {
    return derived;
  }
  const title = (sectionTitle ?? '').trim().toLowerCase();
  if (!title) {
    return null;
  }
  return options.find((o) => o.label.trim().toLowerCase() === title)?.value ?? null;
}

/**
 * Nối thêm một option cho mã không có trong danh mục (mã cũ, hoặc bản ghi đã chuyển Ngưng hiệu lực) để
 * dropdown vẫn hiện được giá trị đang lưu thay vì trống. Trả mảng mới, không sửa mảng đầu vào.
 */
export function withIndicatorTypeOption(
  options: QualityOption<string>[],
  code?: string | null,
  fallbackLabel?: string | null,
): QualityOption<string>[] {
  const value = (code ?? '').trim();
  if (!value || options.some((o) => o.value === value)) {
    return options;
  }
  return [...options, { value, label: (fallbackLabel ?? '').trim() || value }];
}

/** Nhãn của mã Loại chỉ tiêu đã chọn — ghi vào `SECTION_TITLE`. Mã không có trong danh mục → `null`. */
export function indicatorTypeLabelOf(options: QualityOption<string>[], code?: string | null): string | null {
  return options.find((o) => o.value === code)?.label ?? null;
}

/**
 * Có phải hàng thóc/gạo không — suy từ **TÊN HÀNG HÓA**, không phải Loại hàng.
 *
 * Bám đúng `isGaoThocTenHang()` của prototype: cây danh mục để Gạo/Thóc ở cấp MẶT HÀNG, còn Loại
 * hàng chỉ tới mức "Lương thực". Suy từ Loại hàng thì mọi mặt hàng lương thực (kể cả ngô, đậu) đều
 * bị hỏi Loại hạt.
 */
export function riceTypeApplies(goodsName?: string | null): boolean {
  const name = (goodsName ?? '').toLowerCase();
  return name.includes('gạo') || name.includes('thóc');
}

/** Thóc không có tỉ lệ tấm — chỉ gạo mới hiện ô này (prototype `isGaoTenHang`). */
export function brokenRateApplies(goodsName?: string | null): boolean {
  return (goodsName ?? '').toLowerCase().includes('gạo');
}

/**
 * Loại hạt khả dụng theo tên hàng hóa đang chọn: "Gạo hạt ngắn/dài" hoặc "Thóc hạt ngắn/dài".
 *
 * Prototype sinh động theo tiền tố chứ không dùng danh sách cứng (`getLoaiHatPrefix` +
 * `populateLoaiHatSelectOptions`) — chọn Thóc mà hiện "Gạo tẻ/Gạo nếp" là sai nghiệp vụ.
 */
export function riceTypeOptions(goodsName?: string | null): QualityOption[] {
  if (!riceTypeApplies(goodsName)) {
    return [];
  }
  const prefix = brokenRateApplies(goodsName) ? 'Gạo' : 'Thóc';
  return [
    { value: `${prefix} hạt ngắn`, label: `${prefix} hạt ngắn` },
    { value: `${prefix} hạt dài`, label: `${prefix} hạt dài` },
  ];
}

export function getPreservationMethodLabel(value?: string | null): string {
  return (
    QUALITY_PRESERVATION_METHOD_OPTIONS.find((o) => o.value === value)?.label ??
    QUALITY_PRESERVATION_METHOD_LEGACY_LABELS[value ?? ''] ??
    value ??
    ''
  );
}

/** Gộp ĐỦ các hình thức bảo quản thành một chuỗi — trang xem chi tiết (prototype `formatHinhThucBaoQuanFull`). */
export function joinPreservationMethods(values?: string[] | null): string {
  return (values ?? []).map(getPreservationMethodLabel).filter(Boolean).join('; ');
}

/**
 * Ô "Hình thức bảo quản" của bảng danh sách: tối đa 2 giá trị rồi "; ..." (Danh-muc-chi-tieu-kho.md,
 * prototype `formatHinhThucBaoQuanCell`) — cột hẹp, bộ khai nhiều hình thức sẽ đẩy dòng cao vọt.
 */
export function formatPreservationMethodsCell(values?: string[] | null): string {
  const labels = (values ?? []).map(getPreservationMethodLabel).filter(Boolean);
  return labels.length <= 2 ? labels.join('; ') : `${labels.slice(0, 2).join('; ')}; ...`;
}
