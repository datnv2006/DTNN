import moment from 'moment';
import type { PreservationCriteriaOption, PreservationLog, PreservationLogItem } from '../dto/preservation-book.dto';

/**
 * Logic thuần của modal "Ghi chép bảo quản" (đặc tả `So-bao-quan.md` 30/09) — tách khỏi component
 * để kiểm thử được: Kỳ kiểm tra, gom nhóm chỉ tiêu, tự tính Đạt/Không đạt, điều kiện hợp lệ.
 */

/** Nhóm chỉ tiêu theo thứ tự hiển thị của đặc tả: Cảm quan · Kỹ thuật · Hóa lý · Điều kiện bảo quản. */
export const INDICATOR_GROUPS = ['CAM_QUAN', 'KY_THUAT', 'HOA_LY', 'DIEU_KIEN_BQ'] as const;
export type IndicatorGroup = (typeof INDICATOR_GROUPS)[number];

export const INDICATOR_GROUP_LABELS: Record<IndicatorGroup, string> = {
  CAM_QUAN: 'Cảm quan',
  KY_THUAT: 'Kỹ thuật',
  HOA_LY: 'Hóa lý',
  DIEU_KIEN_BQ: 'Điều kiện bảo quản',
};

/** 3 chỉ tiêu CỐ ĐỊNH nhóm "Điều kiện bảo quản" — luôn hiện, không nằm trong danh mục (criteriaId null). */
export const FIXED_CONDITION_CRITERIA: readonly string[] = [
  'Tình trạng bao bì',
  'Vệ sinh kho',
  'Côn trùng/sinh vật gây hại',
];

/** Kiểu dữ liệu của chỉ tiêu (`PRESERVATION_CRITERIA.DATA_TYPE`). */
export type CriteriaDataType = 'NUMBER' | 'TEXT' | 'DATE' | 'BOOL' | 'DROPDOWN' | 'MULTISELECT' | 'CHECKLIST';

/** Một dòng chỉ tiêu trên modal = bản ghi sẽ lưu + thông tin chỉ dùng để vẽ ô nhập. */
export interface LogItemRow extends PreservationLogItem {
  /** Khóa ổn định cho `@for`. */
  key: string;
  dataType: CriteriaDataType;
  options: { code: string; label: string }[];
  /** Nhóm Kỹ thuật kiểu Số có ngưỡng đọc được → Đạt/Không đạt do hệ thống tự tính, khóa thao tác tay. */
  autoPass: boolean;
}

/** Ngày kiểm tra hiển thị `dd/MM/yyyy HH:mm` (đặc tả) — không kèm giây như định dạng ngày-giờ chung. */
export function formatLogDateTime(value?: string | null): string {
  if (!value) {
    return '';
  }
  const parsed = moment(value, moment.ISO_8601, true);
  return parsed.isValid() ? parsed.format('DD/MM/YYYY HH:mm') : '';
}

const ROMAN_QUARTER = ['I', 'II', 'III', 'IV'];

/**
 * "Kỳ kiểm tra" tự sinh theo Loại kiểm tra + Ngày kiểm tra: Tuần 39/2026 · Tháng 09/2026 ·
 * Quý III/2026 · Năm 2026. Hàng ngày / Đột xuất KHÔNG có kỳ → chuỗi rỗng (ẩn ô).
 */
export function checkPeriodText(checkType: string | null | undefined, date: Date | null | undefined): string {
  if (!checkType || !date) {
    return '';
  }
  const at = moment(date);
  if (!at.isValid()) {
    return '';
  }
  switch (checkType) {
    case 'TUAN':
      return `Tuần ${String(at.isoWeek()).padStart(2, '0')}/${at.isoWeekYear()}`;
    case 'THANG':
      return `Tháng ${at.format('MM/YYYY')}`;
    case 'QUY':
      return `Quý ${ROMAN_QUARTER[at.quarter() - 1]}/${at.year()}`;
    case 'NAM':
      return `Năm ${at.year()}`;
    default:
      return '';
  }
}

/** Chỉ tiêu chưa khai Loại chỉ tiêu (dữ liệu cũ): kiểu Số → Kỹ thuật, còn lại → Cảm quan (đặc tả). */
export function groupOfCriteria(criteria: Pick<PreservationCriteriaOption, 'indicatorType' | 'dataType'>): IndicatorGroup {
  const declared = (criteria.indicatorType ?? '').toUpperCase();
  if (declared === 'CAM_QUAN' || declared === 'KY_THUAT' || declared === 'HOA_LY') {
    return declared;
  }
  return normalizeDataType(criteria.dataType) === 'NUMBER' ? 'KY_THUAT' : 'CAM_QUAN';
}

export function normalizeDataType(dataType?: string | null): CriteriaDataType {
  const value = (dataType ?? '').toUpperCase();
  return (['NUMBER', 'TEXT', 'DATE', 'BOOL', 'DROPDOWN', 'MULTISELECT', 'CHECKLIST'] as const).includes(
    value as CriteriaDataType,
  )
    ? (value as CriteriaDataType)
    : 'TEXT';
}

/** Số kiểu Việt ("13,5") hoặc kiểu máy ("13.5") → number; không đọc được → null. */
export function parseLocalNumber(value?: string | null): number | null {
  const text = (value ?? '').trim().replace(/\s/g, '');
  if (!text || !/^-?\d+([.,]\d+)?$/.test(text)) {
    return null;
  }
  const parsed = Number(text.replace(',', '.'));
  return Number.isFinite(parsed) ? parsed : null;
}

export interface Threshold {
  /** `<=` `<` `>=` `>` hoặc khoảng `range`. */
  op: '<=' | '<' | '>=' | '>' | 'range';
  value: number;
  /** Cận trên của khoảng. */
  max?: number;
}

/** Yêu cầu là ngưỡng TỐI THIỂU khi có các chữ này (So-bao-quan.md dòng 168); không có thì là ngưỡng tối đa. */
const MIN_THRESHOLD_WORDS = /tối thiểu|không dưới|ít nhất/i;

/**
 * Đọc ngưỡng số trong Yêu cầu của chỉ tiêu ("≤ 13,5", ">= 5", "10 - 15", "25 °C", "tối thiểu 5"). Không có số → null:
 * đặc tả cho chọn tay Đạt/Không đạt trong trường hợp đó.
 *
 * Số đứng trơn (không kèm dấu so sánh): chứa "tối thiểu" / "không dưới" → ngưỡng tối thiểu (≥), còn lại → ngưỡng tối
 * đa (≤) — đặc tả dòng 168. Trước 21/10 chỉ đọc được khi có dấu so sánh nên "Nhiệt độ khối hạt" (Yêu cầu ghi số trơn)
 * vẫn mở radio cho chấm tay (tester 21/10).
 */
export function parseThreshold(requirement?: string | null): Threshold | null {
  const text = (requirement ?? '').replaceAll('≤', '<=').replaceAll('≥', '>=');
  const compare = /(<=|>=|<|>)\s*(-?\d+(?:[.,]\d+)?)/.exec(text);
  if (compare) {
    const value = parseLocalNumber(compare[2]);
    return value == null ? null : { op: compare[1] as Threshold['op'], value };
  }
  // Số phải ĐỨNG RIÊNG: ký tự ngay trước không phải chữ / chữ số / "_" (đệm 1 khoảng trắng cho số ở đầu chuỗi). Vừa chỉ thử
  // khớp từ đầu dãy chữ số (không quét lại từng chữ số, tránh backtracking O(n²)), vừa bỏ số dính trong mã như "ST1", "WS3",
  // "CT_BQ_T03" — không phải ngưỡng (tester 26/10: Yêu cầu "Mô tả ST1" bị đọc thành "≤ 1", đo 100 thành Không đạt).
  const range = /[^\p{L}\p{N}_](-?\d+(?:[.,]\d+)?)\s*(?:-|–|÷|đến)\s*(-?\d+(?:[.,]\d+)?)/u.exec(` ${text}`);
  if (range) {
    const min = parseLocalNumber(range[1]);
    const max = parseLocalNumber(range[2]);
    return min == null || max == null ? null : { op: 'range', value: min, max };
  }
  const plain = /[^\p{L}\p{N}_](-?\d+(?:[.,]\d+)?)/u.exec(` ${text}`);
  const value = plain ? parseLocalNumber(plain[1]) : null;
  if (value == null) {
    return null;
  }
  return { op: MIN_THRESHOLD_WORDS.test(text) ? '>=' : '<=', value };
}

/**
 * Tự tính Đạt (1) / Không đạt (0) cho chỉ tiêu Kỹ thuật kiểu Số — ƯU TIÊN "Kết quả đo thực tế"
 * (nhập tay), chỉ dùng "Số liệu IoT" khi ô nhập tay còn trống. Chưa có số nào → null.
 */
export function autoPassOf(requirement: string | null | undefined, measured?: string | null, iot?: string | null): number | null {
  const threshold = parseThreshold(requirement);
  const value = parseLocalNumber(measured) ?? parseLocalNumber(iot);
  if (!threshold || value == null) {
    return null;
  }
  switch (threshold.op) {
    case '<=':
      return value <= threshold.value ? 1 : 0;
    case '<':
      return value < threshold.value ? 1 : 0;
    case '>=':
      return value >= threshold.value ? 1 : 0;
    case '>':
      return value > threshold.value ? 1 : 0;
    default:
      return value >= threshold.value && value <= (threshold.max ?? threshold.value) ? 1 : 0;
  }
}

/** Kiểu Chuỗi (và nhóm Điều kiện bảo quản cố định) không có ô giá trị — chỉ chọn Đạt/Không đạt. */
export function needsValue(row: Pick<LogItemRow, 'dataType' | 'indicatorType'>): boolean {
  return row.indicatorType !== 'DIEU_KIEN_BQ' && row.dataType !== 'TEXT';
}

/**
 * Dựng các dòng chỉ tiêu của modal từ danh mục vừa nạp, GIỮ kết quả đã nhập của dòng cùng chỉ tiêu
 * (dùng khi mở lại một ghi chép đã lưu). Nhóm Điều kiện bảo quản cố định luôn nối ở cuối.
 */
export function buildLogItemRows(criteria: PreservationCriteriaOption[], saved: PreservationLogItem[] = []): LogItemRow[] {
  const savedByCriteria = new Map(saved.filter((item) => item.criteriaId != null).map((item) => [item.criteriaId, item]));
  const savedFixed = new Map(
    saved.filter((item) => item.criteriaId == null).map((item) => [(item.criteriaName ?? '').trim(), item]),
  );
  const rows: LogItemRow[] = [];
  for (const group of INDICATOR_GROUPS) {
    if (group === 'DIEU_KIEN_BQ') {
      continue;
    }
    for (const item of criteria.filter((candidate) => groupOfCriteria(candidate) === group)) {
      const dataType = normalizeDataType(item.dataType);
      const previous = savedByCriteria.get(item.criteriaId);
      const requirement = item.requirement ?? null;
      rows.push({
        key: `C${item.criteriaId}`,
        criteriaId: item.criteriaId,
        indicatorType: group,
        criteriaName: item.criteriaName ?? '',
        measureUnit: item.measureUnit ?? null,
        requirement,
        measuredValue: previous?.measuredValue ?? null,
        iotValue: previous?.iotValue ?? null,
        iotAt: previous?.iotAt ?? null,
        isPass: previous?.isPass ?? null,
        failReason: previous?.failReason ?? null,
        dataType,
        options: item.values ?? [],
        autoPass: group === 'KY_THUAT' && dataType === 'NUMBER' && parseThreshold(requirement) != null,
      });
    }
  }
  for (const name of FIXED_CONDITION_CRITERIA) {
    const previous = savedFixed.get(name);
    rows.push({
      key: `F${name}`,
      criteriaId: null,
      indicatorType: 'DIEU_KIEN_BQ',
      criteriaName: name,
      measureUnit: null,
      requirement: null,
      measuredValue: null,
      isPass: previous?.isPass ?? null,
      failReason: previous?.failReason ?? null,
      dataType: 'TEXT',
      options: [],
      autoPass: false,
    });
  }
  return rows.map((row, index) => ({ ...row, seqNo: index + 1 }));
}

/** Các dòng của một ghi chép ĐÃ LƯU để xem lại — dùng đúng bản chụp, không tra lại danh mục. */
export function rowsFromSavedItems(items: PreservationLogItem[] = []): LogItemRow[] {
  return items.map((item, index) => ({
    ...item,
    key: `S${item.id ?? index}`,
    dataType: 'TEXT',
    options: [],
    autoPass: false,
  }));
}

/** Lý do một dòng chưa hợp lệ; rỗng = hợp lệ. Đặc tả: mỗi chỉ tiêu phải VỪA tích VỪA có giá trị. */
export function itemProblems(row: LogItemRow): ('value' | 'result' | 'reason')[] {
  const problems: ('value' | 'result' | 'reason')[] = [];
  if (needsValue(row) && !(row.measuredValue ?? '').trim()) {
    problems.push('value');
  }
  if (row.isPass == null) {
    problems.push('result');
  } else if (row.isPass === 0 && !(row.failReason ?? '').trim()) {
    problems.push('reason');
  }
  return problems;
}

/** Lý do một chỉ tiêu chưa hoàn tất — nhãn trong popup "Chưa thể ký số" (So-bao-quan.md, nút Ký số ngay). */
export type ItemProblemReason = 'valueAuto' | 'result' | 'reason' | 'none' | 'value';

/**
 * Gộp các ô thiếu của một dòng thành MỘT lý do như đặc tả: Chưa nhập Kết quả đo thực tế (hoặc lấy từ IoT) — chỉ tiêu tự
 * chấm theo ngưỡng · Chưa tích Đạt/Không đạt · Chọn Không đạt nhưng chưa nhập Mô tả lý do · Chưa đánh giá (thiếu cả hai) ·
 * Đã tích nhưng chưa nhập giá trị thực tế. Dòng đủ → null.
 */
export function itemProblemReason(row: LogItemRow): ItemProblemReason | null {
  const problems = itemProblems(row);
  if (!problems.length) {
    return null;
  }
  if (problems.includes('reason')) {
    return 'reason';
  }
  if (problems.includes('value')) {
    if (row.autoPass) {
      return 'valueAuto';
    }
    return problems.includes('result') ? 'none' : 'value';
  }
  return 'result';
}

// ───────────── Kết luận buổi kiểm tra + cột nhật ký (đặc tả 21/10) ─────────────

/** Nhãn thanh tổng hợp đầu popup Ghi chép: ĐANG KIỂM TRA · ĐẠT QUY CHUẨN · KHÔNG ĐẠT. */
export type LogVerdict = 'CHECKING' | 'PASS' | 'FAIL';

export interface LogVerdictSummary {
  verdict: LogVerdict;
  passed: number;
  failed: number;
}

/**
 * Thanh tổng hợp đánh giá: chưa có chỉ tiêu hoặc còn chỉ tiêu chưa tích → ĐANG KIỂM TRA; đánh giá đủ mà tất cả Đạt →
 * ĐẠT QUY CHUẨN; đánh giá đủ và có chỉ tiêu Không đạt → KHÔNG ĐẠT.
 */
export function logVerdict(items: readonly Pick<PreservationLogItem, 'isPass'>[] | null | undefined): LogVerdictSummary {
  const rows = items ?? [];
  const passed = rows.filter((row) => row.isPass === 1).length;
  const failed = rows.filter((row) => row.isPass === 0).length;
  if (!rows.length || passed + failed < rows.length) {
    return { verdict: 'CHECKING', passed, failed };
  }
  return { verdict: failed ? 'FAIL' : 'PASS', passed, failed };
}

/** Badge cột "Nội dung kiểm tra": số chỉ tiêu theo nhóm, chỉ nhóm có chỉ tiêu, theo thứ tự đặc tả. */
export function logContentBadges(
  items: readonly Pick<PreservationLogItem, 'indicatorType'>[] | null | undefined,
): { group: IndicatorGroup; label: string; count: number }[] {
  const rows = items ?? [];
  return INDICATOR_GROUPS.map((group) => ({
    group,
    label: INDICATOR_GROUP_LABELS[group],
    count: rows.filter((row) => row.indicatorType === group).length,
  })).filter((badge) => badge.count > 0);
}

/** Cột "Kết quả kiểm tra": Đạt khi mọi chỉ tiêu Đạt, Không đạt khi có chỉ tiêu Không đạt; chưa có chỉ tiêu → null. */
export function logPassed(items: readonly Pick<PreservationLogItem, 'isPass'>[] | null | undefined): boolean | null {
  const rows = items ?? [];
  if (!rows.length) {
    return null;
  }
  return !rows.some((row) => row.isPass === 0);
}

/** Khóa dịch cột "Trạng thái xử lý"; dòng không có sự cố → null (hiển thị "—"). */
export function incidentStatusKey(status: string | null | undefined): string | null {
  if (status === 'DA_XU_LY') {
    return 'qualityPreservationBook.incident.statusResolved';
  }
  return status === 'DANG_XU_LY' ? 'qualityPreservationBook.incident.statusProcessing' : null;
}

/** Khóa dịch cột "Phạm vi xử lý"; chưa nhập kết quả → null (hiển thị "—"). */
export function incidentScopeKey(scope: string | null | undefined): string | null {
  if (scope === 'OUT_AUTHORITY') {
    return 'qualityPreservationBook.incident.scopeOut';
  }
  return scope === 'IN_AUTHORITY' ? 'qualityPreservationBook.incident.scopeIn' : null;
}

/** Hàm dịch rút gọn để util không phụ thuộc `TranslateService` (component truyền `translate.instant`). */
export type IncidentTranslate = (key: string, params?: Record<string, unknown>) => string;

/**
 * Dòng tóm tắt đối tượng có sự cố của Sổ Vật tư - thiết bị (So-bao-quan.md dòng 121): "Phụ kiện: <Tên> (<Mã>) — SL: 2" hoặc
 * "Hàng hóa — SL: 5"; không có Số lượng thì bỏ phần "— SL". Dòng chưa nhập đối tượng (null) → `null` ⇒ không hiện gì — tự nhiên
 * loại sổ Lương thực / Muối vì họ không bao giờ có đối tượng.
 *
 * "Tên (Mã)" của phụ kiện là chuỗi BE lưu sẵn lúc nhập nên phụ kiện sau này hết hiệu lực vẫn hiện đúng.
 */
export function incidentTargetSummary(
  log: Pick<PreservationLog, 'incidentTarget' | 'incidentAccessoryName' | 'incidentQty'>,
  translate: IncidentTranslate,
): string | null {
  if (!log.incidentTarget) {
    return null;
  }
  const name = (log.incidentAccessoryName ?? '').trim();
  let base: string;
  if (log.incidentTarget === 'ACCESSORY') {
    base = name
      ? translate('qualityPreservationBook.incident.summaryAccessory', { name })
      : translate('qualityPreservationBook.incident.targetAccessory');
  } else {
    base = translate('qualityPreservationBook.incident.targetGoods');
  }
  const qty = log.incidentQty;
  return qty == null ? base : `${base} ${translate('qualityPreservationBook.incident.summaryQty', { qty })}`;
}

/** Nhãn ô Số lượng theo đối tượng: "Số lượng hàng hóa có sự cố" / "Số lượng phụ kiện có sự cố". */
export function incidentQtyLabelKey(target: string | null | undefined): string {
  return target === 'ACCESSORY'
    ? 'qualityPreservationBook.incident.qtyAccessory'
    : 'qualityPreservationBook.incident.qtyGoods';
}

/** Số lượng có sự cố hợp lệ khi để trống hoặc là số nguyên > 0 (md dòng 207). */
export function isValidIncidentQty(value: unknown): boolean {
  if (value === null || value === undefined || `${value}`.trim() === '') {
    return true;
  }
  const quantity = Number(value);
  return Number.isInteger(quantity) && quantity > 0;
}
