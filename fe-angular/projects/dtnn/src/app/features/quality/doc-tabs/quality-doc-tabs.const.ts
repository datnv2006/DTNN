/**
 * 2 màn chứng từ của QLCL ("Kiểm tra chất lượng", "Quy trình kiểm tra kho") có bộ tab biên bản CỐ
 * ĐỊNH — khác nhập/xuất là mỗi quy trình một bộ nên phải đi menu động. hanx chốt 29/09: khai tab vào
 * AP_DOMAIN rồi lấy chứng từ theo đó, thêm/bớt biên bản không phải sửa code.
 *
 * Một nhóm loại hàng = một `AP_DOMAIN.TYPE` {@link qlclTabDomainType}; mỗi dòng là một tab:
 * `CODE` = `DOC_TYPE_CODE`, `NAME` = nhãn tab, `VALUE` = thứ tự (API trả theo CODE nên phải tự xếp).
 */

/** Chiều của chứng từ lập/tra từ màn QLCL. Màn "Kiểm tra chất lượng" của prototype mở ở giai đoạn
 * Trước khi nhập kho (`phase=truoc-nhap`); biên bản của luồng xuất hiện ở cây quy trình xuất hàng. */
export const QLCL_DOC_DIRECTION = 'import' as const;

export interface QualityDocGroup {
  /** Mã nhóm (nút Loại hàng) — LT: Lương thực · MUOI: Muối · VT: Vật tư - thiết bị; giữ trên query `?group=`. */
  code: string;
  labelKey: string;
  /**
   * Hậu tố `AP_DOMAIN.TYPE` (`QLCL_TAB_<mã>`) của dãy tab biên bản; bỏ trống = dùng `code`. Lương thực và Muối
   * dùng CHUNG một bộ tab (`LTM`) nên hai nút cùng trỏ về đó.
   */
  tabGroup?: string;
  /**
   * Mã loại hàng (`GOODS_CATEGORY.CATEGORY_CODE`) gửi BE làm `goodsGroup` để danh sách chỉ hiện biên bản của hàng
   * nhóm này. Bỏ trống = không lọc theo hàng (Vật tư - thiết bị, Kho).
   */
  goodsGroup?: string;
  /**
   * Có thanh lọc LOẠI KIỂM TRA (bắt buộc) + Quý (Định kỳ) + Ngày kiểm tra (Đột xuất) và dải tab theo Loại kiểm tra hay
   * không (MD Tổng quan §1.1, §3.1). Vật tư - thiết bị dùng bộ Loại kiểm tra riêng (`inspectionProfile: 'VT'`); ô Mốc định kỳ của
   * Vật tư - thiết bị CHƯA có (chờ chốt danh mục mốc + ô lưu mốc).
   */
  inspectionFilter?: boolean;
  /**
   * Bộ Loại kiểm tra của nhóm có thanh lọc: `LTM` (Lương thực, Muối — mặc định) hoặc `VT` (Vật tư - thiết bị: có Sau khi nhập tạm,
   * không có Sau khi nhập kho, không có ô Quý / Ngày kiểm tra). Xem {@link QUALITY_INSPECTION_PROFILES}.
   */
  inspectionProfile?: QualityInspectionProfileKey;
}

/** Hậu tố `QLCL_TAB_<…>` thật của nhóm. */
export function qualityTabGroup(group: Pick<QualityDocGroup, 'code' | 'tabGroup'>): string {
  return group.tabGroup ?? group.code;
}

export interface QualityDocScreen {
  titleKey: string;
  /** Hơn 1 nhóm thì hiện hàng nút "Loại hàng" để chuyển nhóm. */
  groups: QualityDocGroup[];
  /** Danh sách KHÔNG hiện bản Đã hủy ở mọi tab của màn (MD Tổng quan §1.3: "Bản ghi Đã hủy không hiện trên danh sách"). */
  hideCancelled?: boolean;
  /** Như `hideCancelled` nhưng chỉ cho các tab này (màn mà MD chỉ ẩn Đã hủy ở một số biên bản). */
  hideCancelledDocCodes?: readonly string[];
}

export type QualityDocScreenKey = 'KTCL' | 'KHO';

export const QUALITY_DOC_SCREENS: Record<QualityDocScreenKey, QualityDocScreen> = {
  KTCL: {
    titleKey: 'qualityDocTabs.screen.ktcl',
    groups: [
      { code: 'LT', labelKey: 'qualityDocTabs.group.lt', tabGroup: 'LTM', goodsGroup: 'LT', inspectionFilter: true },
      {
        code: 'MUOI',
        labelKey: 'qualityDocTabs.group.muoi',
        tabGroup: 'LTM',
        goodsGroup: 'MUOI',
        inspectionFilter: true,
      },
      { code: 'VT', labelKey: 'qualityDocTabs.group.vt', inspectionFilter: true, inspectionProfile: 'VT' },
    ],
    hideCancelled: true,
  },
  KHO: {
    titleKey: 'qualityDocTabs.screen.kho',
    groups: [{ code: 'KHO', labelKey: 'qualityDocTabs.group.kho' }],
    // MD: Biên bản bàn giao kho Đã hủy không hiện ở danh sách; Biên bản nghiệm thu bảo quản vẫn hiện (chỉ Xem văn bản).
    hideCancelledDocCodes: ['BBBGK'],
  },
};

/** Trạng thái duyệt BE loại khỏi danh sách theo `QualityDocScreen.hideCancelled*` (`AppConstants.ApprovalStatus.DA_HUY`). */
const CANCELLED_STATUS = 'DaHuy';

/** Trạng thái gửi BE (`excludeApprovalStatuses`) để tab `docTypeCode` của màn không hiện bản Đã hủy; rỗng = hiện đủ. */
export function qualityExcludedApprovalStatuses(
  screen: Pick<QualityDocScreen, 'hideCancelled' | 'hideCancelledDocCodes'>,
  docTypeCode: string,
): string[] {
  return screen.hideCancelled || screen.hideCancelledDocCodes?.includes(docTypeCode) ? [CANCELLED_STATUS] : [];
}

export function qlclTabDomainType(groupCode: string): string {
  return `QLCL_TAB_${groupCode}`;
}

/**
 * Tham số URL của nút "Thêm mới": biểu mẫu của tab + mã nhóm đang chọn (`goodsGroup` = LT / MUOI / VT / KHO, cùng giá trị với lúc
 * mở xem / sửa). Form lập mới nhờ đó biết ngay là phiếu Lương thực hay Muối, không phải đợi chọn Số hợp đồng.
 */
export function qualityAddQueryParams(
  docCode: string,
  group: Pick<QualityDocGroup, 'code'> | undefined,
  returnUrl: string,
  inspection?: QualityInspectionFilter | null,
): Record<string, string> {
  return {
    docCode,
    direction: QLCL_DOC_DIRECTION,
    returnUrl,
    entrySource: 'QUALITY',
    ...(group ? { goodsGroup: group.code } : {}),
    // Form lập mới điền sẵn + khóa Loại kiểm tra theo thanh lọc đầu màn (MD Tổng quan §1.1: ô này ẩn khỏi form).
    ...(inspection?.kind ? { inspectionKind: inspection.kind } : {}),
    ...(inspection?.kind === QUALITY_INSPECTION_KIND.periodic && inspection.quarter
      ? { inspectionPeriodNo: String(inspection.quarter) }
      : {}),
    ...(inspection?.kind === QUALITY_INSPECTION_KIND.adHoc && inspection.date
      ? { inspectionDate: inspection.date }
      : {}),
  };
}

export interface QualityDocTab {
  docTypeCode: string;
  label: string;
}

/** Dòng AP_DOMAIN → tab, xếp theo `VALUE` (số); thiếu/sai số thì xuống cuối, cùng thứ tự thì theo CODE. */
export function toQualityDocTabs(
  rows: ReadonlyArray<{ code: string; name?: string | null; value?: string | null }>,
): QualityDocTab[] {
  const order = (v?: string | null): number => {
    const n = Number(v);
    return v != null && v !== '' && Number.isFinite(n) ? n : Number.MAX_SAFE_INTEGER;
  };
  return [...rows]
    .filter((r) => !!r.code?.trim())
    .sort((a, b) => order(a.value) - order(b.value) || a.code.localeCompare(b.code))
    .map((r) => ({ docTypeCode: r.code.trim(), label: r.name?.trim() || r.code.trim() }));
}

// ===== Thanh lọc Loại kiểm tra · Quý · Ngày kiểm tra (Lương thực, Muối) ==========================================
// MD 21/10/2026: Tổng quan §1.1 (thanh lọc), §3.1 (tab theo Loại kiểm tra), §1.4 (tham số URL `lkt` / `lktDk` / `lktNgay`).

/** `AP_DOMAIN.TYPE` của Loại kiểm tra Lương thực, Muối: nhãn lấy ở đây (0 … 4; mã 5 "Sau khi xuất kho" không dùng ở màn này). */
export const QUALITY_INSPECTION_KIND_DOMAIN = 'INSPECTION_KIND_LT';

/** `AP_DOMAIN.TYPE` của Loại kiểm tra Vật tư - thiết bị: màn này dùng 0 · 2 · 3 · 4 · 6 (mã 7 "Trước khi hết hạn lưu kho" không có trong MD). */
export const QUALITY_INSPECTION_KIND_DOMAIN_VT = 'INSPECTION_KIND_VT';

/** Mã Loại kiểm tra (`DOC_HEADER.INSPECTION_KIND`). */
export const QUALITY_INSPECTION_KIND = {
  beforeImport: '0',
  afterImport: '1',
  periodic: '2',
  adHoc: '3',
  beforeExport: '4',
  /** Chỉ Vật tư - thiết bị. */
  afterTempImport: '6',
} as const;

/**
 * Dải tab theo Loại kiểm tra, đúng thứ tự MD Tổng quan §3.1. Khóa = mã Loại kiểm tra, giá trị = `DOC_TYPE_CODE` của tab.
 * Tên tab lấy ở `AP_DOMAIN QLCL_TAB_LTM`; mã có ở đây mà AP_DOMAIN không (hoặc đã tắt) thì tab không hiện.
 * Thêm/bớt biên bản của MỘT Loại kiểm tra phải sửa bảng này (AP_DOMAIN chỉ khai tab dùng chung, không chia theo Loại).
 */
export const QUALITY_LTM_TABS_BY_KIND: Readonly<Record<string, readonly string[]>> = {
  [QUALITY_INSPECTION_KIND.beforeImport]: ['BBBGHSO', 'BBLM', 'BBBGM', 'PKTCL'],
  [QUALITY_INSPECTION_KIND.afterImport]: ['BBNDK_CL', 'BBKTNK_CL', 'BBKTDK', 'BBLM', 'BBBGM', 'PKNCL'],
  [QUALITY_INSPECTION_KIND.periodic]: ['BBLM', 'BBBGM', 'PKNCL'],
  [QUALITY_INSPECTION_KIND.adHoc]: ['BBLM', 'BBBGM', 'PKNCL'],
  [QUALITY_INSPECTION_KIND.beforeExport]: ['BBLM', 'BBBGM', 'PKNCL'],
};

/** Tab KHÔNG lọc danh sách theo Loại kiểm tra — form không có ô này (MD Tổng quan §1.1): Biên bản kiểm tra độ kín lô hàng. */
export const QUALITY_TABS_WITHOUT_KIND_FILTER: readonly string[] = ['BBKTDK'];

/**
 * Dải tab Vật tư - thiết bị theo Loại kiểm tra, đúng thứ tự MD Tổng quan §3.2. Tên tab lấy ở `AP_DOMAIN QLCL_TAB_VT`; mã có ở đây mà
 * AP_DOMAIN không có thì tab không hiện. Chưa có "Biên bản kiểm tra số lượng hàng hóa" (Trước khi nhập kho, đứng sau Biên bản kiểm tra
 * hồ sơ kỹ thuật): chưa có biểu mẫu — khi có thì khai vào AP_DOMAIN và thêm mã vào Trước khi nhập kho ở đây.
 */
export const QUALITY_VT_TABS_BY_KIND: Readonly<Record<string, readonly string[]>> = {
  // BBKTSL (Biên bản kiểm tra số lượng hàng hóa) ngay sau BBKTKT — thứ tự tab §3.2, AP_DOMAIN QLCL_TAB_VT VALUE 1.5
  [QUALITY_INSPECTION_KIND.beforeImport]: ['BBKTKT', 'BBKTSL', 'BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH'],
  [QUALITY_INSPECTION_KIND.afterTempImport]: ['BBTGN_VT', 'BBKTCTCL'],
  [QUALITY_INSPECTION_KIND.periodic]: ['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH'],
  [QUALITY_INSPECTION_KIND.adHoc]: ['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH'],
  [QUALITY_INSPECTION_KIND.beforeExport]: ['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH'],
};

/** Tab Vật tư - thiết bị KHÔNG lọc danh sách theo Loại kiểm tra — form không có ô này (MD Tổng quan §1.1): Biên bản đối chiếu các chỉ tiêu chất lượng. */
export const QUALITY_VT_TABS_WITHOUT_KIND_FILTER: readonly string[] = ['BBKTCTCL'];

export type QualityInspectionProfileKey = 'LTM' | 'VT';

export interface QualityInspectionProfile {
  /** `AP_DOMAIN.TYPE` lấy nhãn Loại kiểm tra. */
  domain: string;
  /** Mã Loại kiểm tra theo THỨ TỰ hiển thị của MD (khoá số của object luôn xếp tăng dần nên không dùng được làm thứ tự). */
  kindOrder: readonly string[];
  tabsByKind: Readonly<Record<string, readonly string[]>>;
  tabsWithoutKindFilter: readonly string[];
  /**
   * Ô thứ 2 khi chọn Định kỳ: `QUARTER` = Quý I–IV (mặc định quý hiện tại, Lương thực, Muối); `MILESTONE` = Mốc định kỳ của Vật tư
   * (3 mốc, không mặc định — bắt chọn, chưa chọn thì ẩn tab + danh sách). Cả hai lưu ở ô `INSPECTION_PERIOD_NO` của biên bản
   * (số nguyên) và lọc bằng `inspectionPeriodNo`.
   */
  periodKind: 'QUARTER' | 'MILESTONE';
  /** Có ô NGÀY KIỂM TRA (Đột xuất) trên thanh lọc — chỉ Lương thực, Muối. */
  adHocDate: boolean;
}

export const QUALITY_INSPECTION_PROFILES: Readonly<Record<QualityInspectionProfileKey, QualityInspectionProfile>> = {
  LTM: {
    domain: QUALITY_INSPECTION_KIND_DOMAIN,
    kindOrder: ['0', '1', '2', '3', '4'],
    tabsByKind: QUALITY_LTM_TABS_BY_KIND,
    tabsWithoutKindFilter: QUALITY_TABS_WITHOUT_KIND_FILTER,
    periodKind: 'QUARTER',
    adHocDate: true,
  },
  VT: {
    domain: QUALITY_INSPECTION_KIND_DOMAIN_VT,
    kindOrder: ['0', '6', '2', '3', '4'],
    tabsByKind: QUALITY_VT_TABS_BY_KIND,
    tabsWithoutKindFilter: QUALITY_VT_TABS_WITHOUT_KIND_FILTER,
    periodKind: 'MILESTONE',
    adHocDate: false,
  },
};

/**
 * `AP_DOMAIN.TYPE` của Mốc định kỳ Vật tư - thiết bị (MD Tổng quan §1.1): CODE `1` Trước khi hết hạn bảo hành · `2` Trước khi hết
 * hạn lưu kho 6 tháng · `3` Năm thứ 6 lưu kho. Mã số này là giá trị lưu ở ô `INSPECTION_PERIOD_NO` của biên bản.
 */
export const QUALITY_INSPECTION_MILESTONE_DOMAIN = 'INSPECTION_MILESTONE_VT';

/** Mã Mốc định kỳ Vật tư theo thứ tự MD. */
export const QUALITY_VT_MILESTONES: readonly number[] = [1, 2, 3];

export interface QualityMilestoneOption {
  value: number;
  /** Khóa i18n dự phòng. */
  labelKey: string;
  /** Tên theo `AP_DOMAIN` (thắng khóa i18n khi có). */
  label?: string;
}

/** Các lựa chọn của ô MỐC ĐỊNH KỲ: 3 mốc của MD, tên lấy ở `AP_DOMAIN` (chỉ mốc còn hiệu lực); trống/lỗi ⇒ đủ 3 mốc với nhãn i18n. */
export function toQualityMilestones(
  rows: ReadonlyArray<{ code: string; name?: string | null }> | null | undefined,
): QualityMilestoneOption[] {
  const names = new Map(
    (rows ?? []).filter((r) => !!r.code?.trim()).map((r) => [r.code.trim(), r.name?.trim() || undefined]),
  );
  return QUALITY_VT_MILESTONES.filter((code) => names.size === 0 || names.has(String(code))).map((code) => ({
    value: code,
    labelKey: `qualityDocTabs.inspection.milestone.${code}`,
    label: names.get(String(code)),
  }));
}

/** Khóa i18n dự phòng của nhãn Loại kiểm tra khi `AP_DOMAIN` chưa tải được. */
const INSPECTION_KIND_LABEL_KEYS: Readonly<Record<string, string>> = {
  [QUALITY_INSPECTION_KIND.beforeImport]: 'qualityDocTabs.inspection.kind.0',
  [QUALITY_INSPECTION_KIND.afterImport]: 'qualityDocTabs.inspection.kind.1',
  [QUALITY_INSPECTION_KIND.periodic]: 'qualityDocTabs.inspection.kind.2',
  [QUALITY_INSPECTION_KIND.adHoc]: 'qualityDocTabs.inspection.kind.3',
  [QUALITY_INSPECTION_KIND.beforeExport]: 'qualityDocTabs.inspection.kind.4',
  [QUALITY_INSPECTION_KIND.afterTempImport]: 'qualityDocTabs.inspection.kind.6',
};

export interface QualityInspectionKindOption {
  /** Mã Loại kiểm tra. */
  value: string;
  /** Khóa i18n dự phòng. */
  labelKey: string;
  /** Tên theo `AP_DOMAIN` (thắng khóa i18n khi có). */
  label?: string;
}

/** Mã có phải một Loại kiểm tra của bộ `profile` không (ngoài danh sách thì coi như chưa chọn — MD Tổng quan §1.1). */
export function isQualityInspectionKind(
  kind: string | null | undefined,
  profile: QualityInspectionProfileKey = 'LTM',
): kind is string {
  return !!kind && Object.hasOwn(QUALITY_INSPECTION_PROFILES[profile].tabsByKind, kind);
}

/**
 * Các lựa chọn của ô LOẠI KIỂM TRA: 5 loại của MD theo thứ tự MD, tên lấy ở `AP_DOMAIN` (chỉ loại còn hiệu lực).
 * `AP_DOMAIN` trống/lỗi ⇒ vẫn đủ 5 loại với nhãn i18n để màn không bị chặn.
 */
export function toQualityInspectionKinds(
  rows: ReadonlyArray<{ code: string; name?: string | null }> | null | undefined,
  profile: QualityInspectionProfileKey = 'LTM',
): QualityInspectionKindOption[] {
  const names = new Map(
    (rows ?? []).filter((r) => !!r.code?.trim()).map((r) => [r.code.trim(), r.name?.trim() || undefined]),
  );
  return QUALITY_INSPECTION_PROFILES[profile].kindOrder
    .filter((code) => names.size === 0 || names.has(code))
    .map((code) => ({ value: code, labelKey: INSPECTION_KIND_LABEL_KEYS[code], label: names.get(code) }));
}

/** Dải tab của một Loại kiểm tra: đúng bảng `QUALITY_LTM_TABS_BY_KIND`, tab nào AP_DOMAIN không khai thì bỏ. Chưa chọn ⇒ rỗng. */
export function qualityTabsForInspectionKind(
  tabs: readonly QualityDocTab[],
  kind: string | null | undefined,
  profile: QualityInspectionProfileKey = 'LTM',
): QualityDocTab[] {
  if (!isQualityInspectionKind(kind, profile)) {
    return [];
  }
  const byCode = new Map(tabs.map((t) => [t.docTypeCode, t]));
  return QUALITY_INSPECTION_PROFILES[profile].tabsByKind[kind]
    .map((code) => byCode.get(code))
    .filter((tab): tab is QualityDocTab => !!tab);
}

/** Giá trị thanh lọc đang chọn (Lương thực, Muối). */
export interface QualityInspectionFilter {
  /** Mã Loại kiểm tra; `null` = chưa chọn. */
  kind: string | null;
  /** Quý 1..4 — chỉ có nghĩa khi Định kỳ. */
  quarter: number | null;
  /** Ngày kiểm tra `yyyy-MM-dd` — chỉ có nghĩa khi Đột xuất. */
  date: string | null;
}

/** Quý 1..4 của ngày `now` (theo giờ máy). */
export function currentQuarter(now: Date): number {
  return Math.floor(now.getMonth() / 3) + 1;
}

/** Quý từ tham số URL `lktDk` (`Q1`..`Q4`, nhận cả `1`..`4`); thiếu / sai ⇒ quý hiện tại (MD Tổng quan §1.4). */
export function parseQuarterParam(raw: string | null | undefined, now: Date): number {
  const match = /^Q?([1-4])$/i.exec(raw?.trim() ?? '');
  return match ? Number(match[1]) : currentQuarter(now);
}

/** Quý → tham số URL `lktDk` (`Q1`..`Q4`). */
export function quarterParam(quarter: number): string {
  return `Q${quarter}`;
}

/** Ngày theo GIỜ MÁY → `yyyy-MM-dd` (không đi qua UTC để khỏi lệch ngày). */
export function toIsoDate(date: Date): string {
  const pad = (n: number): string => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** `yyyy-MM-dd` → Date lúc 00:00 giờ máy; sai định dạng / ngày không có thật ⇒ `null`. */
export function parseIsoDate(raw: string | null | undefined): Date | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw?.trim() ?? '');
  if (!match) {
    return null;
  }
  const date = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  return toIsoDate(date) === raw?.trim() ? date : null;
}

/** Khoảng chọn của ô NGÀY KIỂM TRA (Đột xuất): chỉ hôm qua và hôm nay, cùng quy tắc Ngày lập (MD Tổng quan §1.1). */
export function adHocDateRange(now: Date): { min: Date; max: Date } {
  const max = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  return { min: new Date(max.getFullYear(), max.getMonth(), max.getDate() - 1), max };
}

/** Ngày từ tham số URL `lktNgay`: chỉ hôm nay / hôm qua được giữ, ngoài khoảng hoặc sai ⇒ hôm nay (MD Tổng quan §1.4). */
export function normalizeAdHocDate(raw: string | null | undefined, now: Date): string {
  const { min, max } = adHocDateRange(now);
  const date = parseIsoDate(raw);
  return date && date >= min && date <= max ? toIsoDate(date) : toIsoDate(max);
}

/** Thanh lọc ở trạng thái mặc định theo Loại kiểm tra: Định kỳ ⇒ quý hiện tại, Đột xuất ⇒ hôm nay. */
export function defaultInspectionFilter(
  kind: string | null,
  now: Date,
  profile: QualityInspectionProfileKey = 'LTM',
): QualityInspectionFilter {
  const valid = isQualityInspectionKind(kind, profile) ? kind : null;
  const { periodKind, adHocDate } = QUALITY_INSPECTION_PROFILES[profile];
  return {
    kind: valid,
    // Lương thực, Muối: quý hiện tại; Vật tư: Mốc định kỳ phải chọn (không mặc định)
    quarter: periodKind === 'QUARTER' && valid === QUALITY_INSPECTION_KIND.periodic ? currentQuarter(now) : null,
    date: adHocDate && valid === QUALITY_INSPECTION_KIND.adHoc ? toIsoDate(now) : null,
  };
}

/** Vật tư - thiết bị chọn Định kỳ mà chưa chọn Mốc định kỳ ⇒ ẩn tab + danh sách, cảnh báo (MD Tổng quan §1.1). */
export function needsInspectionPeriod(filter: QualityInspectionFilter, profile: QualityInspectionProfileKey): boolean {
  return (
    QUALITY_INSPECTION_PROFILES[profile].periodKind === 'MILESTONE' &&
    filter.kind === QUALITY_INSPECTION_KIND.periodic &&
    filter.quarter === null
  );
}

/** Mốc định kỳ từ tham số URL `lktDk` của Vật tư (`1`..`3`); thiếu / sai ⇒ chưa chọn. */
export function parseMilestoneParam(raw: string | null | undefined): number | null {
  const match = /^([1-3])$/.exec(raw?.trim() ?? '');
  return match ? Number(match[1]) : null;
}

/**
 * Thanh lọc khi đổi Loại hàng sang nhóm dùng bộ `profile` KHÁC: Loại kiểm tra không thuộc bộ mới ⇒ chưa chọn (MD Tổng quan §1.1);
 * thuộc cả hai bộ ⇒ giữ Loại, còn Quý / Mốc / Ngày về mặc định của bộ mới (Quý và Mốc là hai khái niệm khác nhau nên không đổi sang nhau).
 */
export function inspectionFilterForProfile(
  filter: QualityInspectionFilter,
  profile: QualityInspectionProfileKey,
  now: Date,
): QualityInspectionFilter {
  if (!isQualityInspectionKind(filter.kind, profile)) {
    return defaultInspectionFilter(null, now, profile);
  }
  return defaultInspectionFilter(filter.kind, now, profile);
}

/** Thanh lọc từ tham số URL `lkt` / `lktDk` / `lktNgay`; Loại kiểm tra lạ ⇒ chưa chọn. */
export function inspectionFilterFromQuery(
  query: { get(name: string): string | null },
  now: Date,
  profile: QualityInspectionProfileKey = 'LTM',
): QualityInspectionFilter {
  const kind = query.get('lkt')?.trim() ?? null;
  const base = defaultInspectionFilter(kind, now, profile);
  if (QUALITY_INSPECTION_PROFILES[profile].periodKind === 'MILESTONE') {
    return {
      ...base,
      quarter: base.kind === QUALITY_INSPECTION_KIND.periodic ? parseMilestoneParam(query.get('lktDk')) : null,
    };
  }
  return {
    ...base,
    quarter: base.kind === QUALITY_INSPECTION_KIND.periodic ? parseQuarterParam(query.get('lktDk'), now) : null,
    date: base.kind === QUALITY_INSPECTION_KIND.adHoc ? normalizeAdHocDate(query.get('lktNgay'), now) : null,
  };
}

/** Thanh lọc → tham số URL (`lkt`, `lktDk`, `lktNgay`); tham số không có nghĩa với Loại kiểm tra đang chọn thì `null` để xóa khỏi URL. */
export function inspectionFilterToQuery(
  filter: QualityInspectionFilter,
  profile: QualityInspectionProfileKey = 'LTM',
): Record<string, string | null> {
  const periodParam = QUALITY_INSPECTION_PROFILES[profile].periodKind === 'MILESTONE' ? String : quarterParam;
  return {
    lkt: isQualityInspectionKind(filter.kind, profile) ? filter.kind : null,
    lktDk: filter.kind === QUALITY_INSPECTION_KIND.periodic && filter.quarter ? periodParam(filter.quarter) : null,
    lktNgay: filter.kind === QUALITY_INSPECTION_KIND.adHoc ? filter.date : null,
  };
}

/** Phần điều kiện lọc theo thanh lọc gửi BE; `{}` khi nhóm không có thanh lọc hoặc tab không lọc theo Loại kiểm tra. */
export interface QualityInspectionSearchParams {
  inspectionKind?: string;
  inspectionPeriodNo?: string;
  inspectionDate?: string;
}

/**
 * Điều kiện BE của tab `docTypeCode` theo thanh lọc: Loại kiểm tra; Định kỳ thêm Quý; Đột xuất thêm Ngày kiểm tra.
 * `filter = null` (nhóm không có thanh lọc) hoặc chưa chọn Loại kiểm tra ⇒ `{}`. Tab `QUALITY_TABS_WITHOUT_KIND_FILTER` ⇒ `{}`.
 */
export function qualityInspectionSearchParams(
  filter: QualityInspectionFilter | null,
  docTypeCode: string,
  profile: QualityInspectionProfileKey = 'LTM',
): QualityInspectionSearchParams {
  if (
    !(filter && isQualityInspectionKind(filter.kind, profile)) ||
    QUALITY_INSPECTION_PROFILES[profile].tabsWithoutKindFilter.includes(docTypeCode)
  ) {
    return {};
  }
  return {
    inspectionKind: filter.kind,
    ...(filter.kind === QUALITY_INSPECTION_KIND.periodic && filter.quarter
      ? { inspectionPeriodNo: String(filter.quarter) }
      : {}),
    ...(filter.kind === QUALITY_INSPECTION_KIND.adHoc && filter.date ? { inspectionDate: filter.date } : {}),
  };
}

/** Hành vi danh sách riêng của một tab (md của tab ghi khác cách màn QLCL đang làm); tab không khai giữ cách chung. */
export interface QualityTabListBehavior {
  /** Ô lọc chữ có placeholder "Nhập <nhãn>". */
  filterPlaceholders: boolean;
  /** Xóa 1 dòng xong báo như xóa nhiều dòng: "Đã xóa bản ghi đã chọn". */
  selectedRecordDeleteText: boolean;
  /** Tên tệp "Xuất danh sách" không kèm ngày: `DANH-SACH-<TÊN TAB KHÔNG DẤU>.xlsx`. */
  exportFileWithoutDate: boolean;
  /** Cột hiện nguyên giá trị đã lưu, không tra nhãn của ô chọn (vd Số hợp đồng: nhãn nguồn là "số - ngày - trích yếu"). */
  plainValueKeys: readonly string[];
  /** Ô lọc Trạng thái lấy nhãn từ danh mục dùng chung APPSTATUS (md 08) thay cho danh sách cố định. */
  statusFromAppStatus: boolean;
}

const DEFAULT_TAB_LIST_BEHAVIOR: QualityTabListBehavior = {
  filterPlaceholders: false,
  selectedRecordDeleteText: false,
  exportFileWithoutDate: false,
  plainValueKeys: [],
  statusFromAppStatus: false,
};

const TAB_LIST_BEHAVIORS: Readonly<Record<string, QualityTabListBehavior>> = {
  // md 08 Biên bản đối chiếu các chỉ tiêu chất lượng (Vật tư - thiết bị, Sau khi nhập tạm)
  BBKTCTCL: {
    filterPlaceholders: true,
    selectedRecordDeleteText: true,
    exportFileWithoutDate: true,
    // md 08 cột "Số hợp đồng": số hợp đồng của biên bản
    plainValueKeys: ['CONTRACT_NO'],
    statusFromAppStatus: true,
  },
  // md 03 Phiếu kiểm nghiệm chất lượng: tên tệp xuất không kèm ngày (DTNN_2026_PM-771)
  PKNCL: { ...DEFAULT_TAB_LIST_BEHAVIOR, exportFileWithoutDate: true },
};

export function qualityTabListBehavior(docTypeCode: string | null | undefined): QualityTabListBehavior {
  return docTypeCode && Object.hasOwn(TAB_LIST_BEHAVIORS, docTypeCode)
    ? TAB_LIST_BEHAVIORS[docTypeCode]
    : DEFAULT_TAB_LIST_BEHAVIOR;
}

/** Nhãn ô lọc → phần sau chữ "Nhập": hạ chữ đầu ("Số hợp đồng" → "số hợp đồng"), giữ nguyên phần còn lại ("QĐ/Lệnh"). */
export function filterPlaceholderSubject(label: string): string {
  const text = label.trim();
  return text ? text.charAt(0).toLocaleLowerCase('vi') + text.slice(1) : '';
}

/** Khóa i18n của ô tìm nhanh theo tab (MD: số phiếu / số biên bản + tên hàng); tab không khai dùng câu chung. */
const QUICK_PLACEHOLDER_KEYS: Readonly<Record<string, string>> = {
  BBBGHSO: 'qualityDocTabs.quickPlaceholderDoc',
  PKNCL: 'qualityDocTabs.quickPlaceholderVoucher',
  // md Phiếu kiểm tra chất lượng: "Tìm theo số phiếu, tên hàng"
  PKTCL: 'qualityDocTabs.quickPlaceholderVoucher',
  // md: "Tìm theo số biên bản, tên hàng" — Biên bản lấy mẫu Lương thực, Muối và 7 biên bản Vật tư - thiết bị
  BBLM: 'qualityDocTabs.quickPlaceholderDoc',
  BBKTKT: 'qualityDocTabs.quickPlaceholderDoc',
  BBKTSL: 'qualityDocTabs.quickPlaceholderDoc',
  BBKTNQ: 'qualityDocTabs.quickPlaceholderDoc',
  BBLDVH: 'qualityDocTabs.quickPlaceholderDoc',
  BBLM_VT: 'qualityDocTabs.quickPlaceholderDoc',
  BBBGM_VT: 'qualityDocTabs.quickPlaceholderDoc',
  BBTGN_VT: 'qualityDocTabs.quickPlaceholderDoc',
  BBKTCTCL: 'qualityDocTabs.quickPlaceholderDoc',
};

export function qualityQuickPlaceholderKey(docTypeCode: string | null | undefined): string {
  return docTypeCode && Object.hasOwn(QUICK_PLACEHOLDER_KEYS, docTypeCode)
    ? QUICK_PLACEHOLDER_KEYS[docTypeCode]
    : 'qualityDocTabs.quickPlaceholder';
}
