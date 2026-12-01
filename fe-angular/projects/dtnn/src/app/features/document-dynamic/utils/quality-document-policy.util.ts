import { scalarText } from '@utils/scalar-text';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';

export type QualityKind = 'HANDOVER' | 'LAB';
export type QualityRows = Record<string, Array<Record<string, any>>>;

/**
 * Chứng từ ngoài loại `LAB` dùng chung hai hành vi của form Phiếu kiểm nghiệm chất lượng (md 02-phieu-kiem-tra-chat-luong): ô Lần kiểm tra
 * chỉ nhận chữ số (ký tự khác bị loại bỏ kèm cảnh báo) và hỏi xác nhận khi đổi "Chỉ số chất lượng theo" lúc đã nhập chỉ tiêu.
 */
export const QUALITY_LAB_STYLE_DOC_CODES: readonly string[] = ['PKTCL'];

export function qualityLabStyleDocApplies(docCode: string | null | undefined): boolean {
  return !!docCode && QUALITY_LAB_STYLE_DOC_CODES.includes(docCode.trim().toUpperCase());
}

/**
 * Phiếu kiểm tra chất lượng (md 02-phieu-kiem-tra-chat-luong, "Theo biên bản bàn giao hồ sơ số"): chọn biên bản ⇒ bảng HỒ SƠ KÈM THEO
 * được thay bằng chứng từ của biên bản đó. Chỉ gắn riêng các mã này, chứng từ khác không bị ảnh hưởng.
 */
export const QUALITY_HANDOVER_REF_DOC_CODES: readonly string[] = ['PKTCL'];
export const QUALITY_HANDOVER_REF_FIELD = 'HANDOVER_DOC_NO';
export const QUALITY_HANDOVER_REF_GRID = 'DOSSIER_DOC';

export function qualityHandoverRefApplies(docCode: string | null | undefined): boolean {
  return !!docCode && QUALITY_HANDOVER_REF_DOC_CODES.includes(docCode.trim().toUpperCase());
}

export const QUALITY_INSPECTION_TIMES_NOTICE = 'Lần kiểm tra chỉ được nhập số (0-9), không nhập chữ hoặc ký tự.';

/** Lần kiểm tra: chỉ giữ chữ số, tối đa 3 ký tự; `stripped` = có ký tự bị loại bỏ hoặc bị cắt. */
export function cleanInspectionTimes(raw: unknown): { value: string; stripped: boolean } {
  const text = scalarText(raw);
  const value = text.replace(/\D/g, '').slice(0, 3);
  return { value, stripped: value !== text };
}

/**
 * Ô INPUT khai dữ liệu số nhưng lọc ký tự bằng code (Lần kiểm tra, DTNN_2026_PM-754) phải là ô chữ: ô số của
 * trình duyệt nhận "e" và trả giá trị rỗng nên bộ lọc không thấy để loại.
 */
export function isDigitsTextField(field: { fieldKey?: string | null }, widgetUpper: string): boolean {
  return widgetUpper === 'INPUT' && field.fieldKey === 'INSPECTION_TIMES';
}

/** Props của ô {@link isDigitsTextField}: vẽ ô chữ, bàn phím số trên điện thoại. */
export function applyDigitsTextProps(field: { fieldKey?: string | null }, widgetUpper: string, props: Record<string, unknown>): void {
  if (isDigitsTextField(field, widgetUpper)) {
    props['dataType'] = 'STRING';
    props['inputmode'] = 'numeric';
  }
}

/** Phiếu kiểm tra chất lượng (Lương thực, Muối): có dòng gợi ý khi chọn Quy chuẩn mà chưa có bảng chỉ tiêu (md 02-phieu-kiem-tra-chat-luong). */
export const QUALITY_STANDARD_HINT_DOC_CODES: readonly string[] = ['PKTCL'];

export const QUALITY_STANDARD_HINT =
  'Chọn Số hợp đồng (Trước khi nhập kho) hoặc đủ Điểm kho, Kho, Ngăn, Lô để tự tải bảng chỉ tiêu theo Tên hàng.';

/** Chỉ số chất lượng theo Quy chuẩn mà bảng CRITERIA còn trống ⇒ hiện {@link QUALITY_STANDARD_HINT}. */
export function qualityStandardHintApplies(
  docCode: string | null | undefined,
  values: Record<string, unknown>,
  criteriaRows: ReadonlyArray<unknown> | null | undefined,
): boolean {
  return (
    !!docCode &&
    QUALITY_STANDARD_HINT_DOC_CODES.includes(docCode.trim().toUpperCase()) &&
    values['CRITERIA_BASIS'] === 'STANDARD' &&
    !criteriaRows?.length
  );
}

/**
 * Biên bản dựng màn chi tiết theo khuôn prototype QLCL Vật tư - thiết bị — md 08 Biên bản đối chiếu các chỉ tiêu chất lượng: nhãn trạng thái
 * cạnh tiêu đề, toolbar theo trạng thái (Xem trước · Bước tiếp theo), bảng Tài liệu đính kèm (cột xóa đầu bảng, "+" cuối bảng, cột Đính kèm
 * có nút Xem), popup Ký số / Từ chối / Hủy / Thông báo theo câu chữ của md. Chứng từ khác giữ giao diện chung của màn chứng từ động.
 */
export const QUALITY_VT_PROTOTYPE_DOC_CODES: readonly string[] = [
  // tab "Sau khi nhập tạm" của màn Kiểm tra chất lượng
  'BBKTCTCL',
  // cùng biên bản ở cây Nhập hàng (Vật tư - thiết bị)
  'BBCT',
];

export function qualityVtPrototypeApplies(docCode: string | null | undefined): boolean {
  return !!docCode && QUALITY_VT_PROTOTYPE_DOC_CODES.includes(docCode.trim().toUpperCase());
}

/**
 * Ô dựng thành ô gõ/tìm có gợi ý thay cho ô chọn (md 08 dòng 57–59: Autocomplete "Nhập/tìm …", tối đa 50 ký tự, gợi ý tối đa 8,
 * mỗi gợi ý hiện Số + dòng "Ngày lập — Trích yếu"; Số lệnh nhập kho không có Trích yếu): Số hợp đồng, Số quyết định, Số lệnh nhập kho.
 */
export const QUALITY_VT_SEARCH_KEYS: readonly string[] = ['CONTRACT_NO', 'DECISION_NO', 'ORDER_NO'];
export const QUALITY_VT_CONTRACT_SUGGEST_LIMIT = 8;

export interface QualityOption {
  value: unknown;
  label?: string | null;
}

/** Chữ thường, bỏ dấu (NFD không tách được đ/Đ nên thay riêng) — để so khớp gần đúng. */
function foldVietnamese(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .toLowerCase();
}

/** Gợi ý Số hợp đồng: khớp chứa, bỏ dấu theo Số hợp đồng và nhãn (gồm Trích yếu); chuỗi rỗng ⇒ các hợp đồng đầu danh sách. */
export function qualityVtContractSuggestions<T extends QualityOption>(
  options: readonly T[],
  query: string | null | undefined,
  limit = QUALITY_VT_CONTRACT_SUGGEST_LIMIT,
): T[] {
  const q = foldVietnamese((query ?? '').trim());
  const hits = q
    ? options.filter((o) => foldVietnamese(`${scalarText(o.value)} ${o.label ?? ''}`).includes(q))
    : options;
  return hits.slice(0, limit);
}

/**
 * Dòng thứ hai của gợi ý — "Ngày lập — Trích yếu" — tách từ nhãn nguồn SQL dạng "số - dd/MM/yyyy - trích yếu" (ngày, trích yếu
 * có thể thiếu). Nhãn không bắt đầu bằng số hợp đồng ⇒ trả nguyên nhãn.
 */
export function qualityVtContractDetail(option: QualityOption): string {
  const value = scalarText(option.value);
  const label = String(option.label ?? '');
  const prefix = `${value} - `;
  if (!label.startsWith(prefix)) {
    return label === value ? '' : label;
  }
  return label.slice(prefix.length).replace(' - ', ' — ');
}

/** Ô Tên hàng (md 08 dòng 60): ô chọn các mặt hàng của hợp đồng, mặc định mặt hàng đầu. */
export const QUALITY_VT_GOODS_KEY = 'GOODS_NAME';

/** Cột Đính kèm của bảng (md 08 dòng 70): .pdf .jpg .jpeg .png .doc .docx .xls .xlsx, tối đa 20MB mỗi tệp. */
export const QUALITY_VT_FILE_ACCEPT = '.pdf,.jpg,.jpeg,.png,.doc,.docx,.xls,.xlsx';
/** Ô Tải lên của popup Hình thức gửi duyệt (md 08 dòng 133): .pdf .jpg .jpeg .png. */
export const QUALITY_VT_SUBMIT_FILE_ACCEPT = '.pdf,.jpg,.jpeg,.png';
export const QUALITY_VT_FILE_MAX_BYTES = 20 * 1024 * 1024;

export function qualityVtFileTooLarge(fileName: string): string {
  return `File "${fileName}" vượt quá 20MB, vui lòng chọn file khác.`;
}

export function qualityVtFileAccepted(fileName: string): boolean {
  const ext = fileName.toLowerCase().slice(fileName.lastIndexOf('.'));
  return QUALITY_VT_FILE_ACCEPT.split(',').includes(ext);
}

export const QUALITY_VT_GRID_HINT_EMPTY = 'Chọn Số hợp đồng để nạp chỉ tiêu theo hợp đồng, hoặc bấm "+" để thêm dòng.';
export const QUALITY_VT_GRID_HINT_ADD = 'Bấm "+" để thêm dòng.';
export const QUALITY_VT_GRID_EMPTY_VIEW = 'Chưa có nội dung kiểm tra.';
export const QUALITY_VT_NEXT_STEP_NOTICE =
  'Chuyển bước tiếp theo — đang cập nhật (sẽ ghép vào luồng cây Nhập/Xuất hàng)';

/** "Đã lưu biên bản đối chiếu các chỉ tiêu chất lượng" — theo tên loại chứng từ, hạ chữ đầu. */
export function qualityVtSavedMessage(docName: string | null | undefined): string {
  const name = (docName ?? '').trim();
  return name ? `Đã lưu ${name.charAt(0).toLocaleLowerCase('vi')}${name.slice(1)}` : 'Đã lưu biên bản';
}

/** Tên khung ký trên bản in theo vai ký (md 08: NGƯỜI LẬP (PHÒNG KỸ THUẬT BẢO QUẢN) → TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN). */
const QUALITY_VT_SIGN_FRAME_LABELS: Readonly<Record<string, string>> = {
  CREATOR: 'NGƯỜI LẬP (PHÒNG KỸ THUẬT BẢO QUẢN)',
  QUALITY_HEAD: 'TRƯỞNG PHÒNG KỸ THUẬT BẢO QUẢN',
};

/** Một chân ký: `key` = mã bước BPMN (cũng là `SIGN_ROLE` của chữ ký đã lưu), `name` = tên khung trên bản in. */
export interface QualityVtSignStep {
  key: string;
  name: string;
}

/** Bước ký theo thứ tự quy trình (API "Người ký") → chân ký kèm tên khung của md 08 (vai lạ thì giữ tên bước). */
export function qualityVtSignSteps(
  steps: ReadonlyArray<{ stepKey: string; stepName: string; signRole: string | null }> | null | undefined,
): QualityVtSignStep[] {
  return (steps ?? []).map((s) => ({
    key: s.stepKey,
    name: QUALITY_VT_SIGN_FRAME_LABELS[String(s.signRole ?? '').toUpperCase()] ?? s.stepName,
  }));
}

export interface QualityVtSignProgress {
  total: number;
  signedCount: number;
  /** Chân ký kế tiếp; `null` = đã ký đủ. */
  next: QualityVtSignStep | null;
  remaining: QualityVtSignStep[];
}

/** Tiến độ ký: chân nào có chữ ký `SIGNED` (theo `SIGN_ROLE` = mã bước) là đã ký. `null` khi không biết các chân ký. */
export function qualityVtSignProgress(
  steps: readonly QualityVtSignStep[],
  signatures: ReadonlyArray<{ signRole?: string | null; signResult?: string | null }> | null | undefined,
): QualityVtSignProgress | null {
  if (!steps.length) {
    return null;
  }
  const signed = new Set(
    (signatures ?? [])
      .filter((s) => String(s.signResult ?? '').toUpperCase() === 'SIGNED')
      .map((s) => String(s.signRole ?? '').toUpperCase()),
  );
  const remaining = steps.filter((s) => !signed.has(s.key.toUpperCase()));
  return { total: steps.length, signedCount: steps.length - remaining.length, next: remaining[0] ?? null, remaining };
}

/** Dòng "Ký chân: <khung> (k/n)" của popup Ký số (md 08); `null` khi không biết tiến độ. */
export function qualityVtSignLabel(progress: QualityVtSignProgress | null): string | null {
  return progress?.next ? `Ký chân: ${progress.next.name} (${progress.signedCount + 1}/${progress.total})` : null;
}

/**
 * Câu báo sau khi ký (md 08 "Ký số và phê duyệt"): còn chân chưa ký ⇒ "Đã ký số chân "<khung>" (k/n). Còn chờ ký: … — biên
 * bản vẫn ở trạng thái Chờ duyệt."; ký đủ ⇒ "Đã ký đủ n/n chân ký — biên bản chuyển trạng thái Đã duyệt.". Không biết chân
 * ký ⇒ câu chung {@link qualityVtApproveMessage}.
 */
export function qualityVtSignedMessage(
  before: QualityVtSignProgress | null,
  after: QualityVtSignProgress | null,
  approved: boolean,
): string {
  if (!(before && after)) {
    return qualityVtApproveMessage(approved);
  }
  if (approved || !after.next) {
    return `Đã ký đủ ${after.total}/${after.total} chân ký — biên bản chuyển trạng thái Đã duyệt.`;
  }
  const signed = before.next?.name ?? '';
  return (
    `Đã ký số chân "${signed}" (${after.signedCount}/${after.total}). Còn chờ ký: ` +
    `${after.remaining.map((s) => s.name).join('; ')} — biên bản vẫn ở trạng thái Chờ duyệt.`
  );
}

/** Gửi duyệt bên ngoài: chuyển thẳng Đã duyệt (md 08 dòng 130, 134); câu báo theo prototype (vtGuiDuyetNotice). */
export const QUALITY_VT_EXTERNAL_SUBMITTED_MESSAGE = 'Đã gửi duyệt (phê duyệt bên ngoài) thành công.';

/**
 * Tên đăng nhập (`preferred_username` của Keycloak — cùng khoá BE dùng cho CREATED_BY) đọc từ access token; token hỏng / thiếu ⇒ `null`.
 */
export function accessTokenUsername(token: string | null | undefined): string | null {
  const part = token?.split('.')[1];
  if (!part) {
    return null;
  }
  try {
    const binary = atob(part.replaceAll('-', '+').replaceAll('_', '/'));
    const json = new TextDecoder().decode(Uint8Array.from(binary, (ch) => ch.codePointAt(0) ?? 0));
    const name = JSON.parse(json)?.preferred_username;
    return typeof name === 'string' && name.trim() ? name.trim() : null;
  } catch {
    return null;
  }
}

/**
 * md 08 R3 (dòng 130, 170): người gửi duyệt phải là người của chân ký đầu (chân người lập) thì mới ký được trước khi gửi. Bước có người
 * chọn sẵn / mặc định khác người đăng nhập, hoặc vai nhiều người giữ mà không có người đăng nhập ⇒ `true` (không gửi duyệt được).
 * Không biết người đăng nhập hoặc bước chưa xác định được người ⇒ `false`, để BE quyết.
 */
export function qualityVtFirstSignerMismatch(
  step: { chosenUsername?: string | null; defaultUsername?: string | null; defaultCandidates?: readonly string[] | null } | null | undefined,
  username: string | null | undefined,
): boolean {
  const me = (username ?? '').trim().toLowerCase();
  if (!step || !me) {
    return false;
  }
  const assigned = (step.chosenUsername ?? step.defaultUsername ?? '').trim().toLowerCase();
  if (assigned) {
    return assigned !== me;
  }
  const candidates = (step.defaultCandidates ?? []).map((c) => c.trim().toLowerCase());
  return candidates.length > 0 && !candidates.includes(me);
}

/** Câu báo R3 (prototype ktBaoKhongCoChan): chức vụ của người lập không có chân ký trong biên bản. */
export function qualityVtNoSignerMessage(positionName: string | null | undefined): string {
  const position = (positionName ?? '').trim();
  return position
    ? `Không gửi duyệt được: chức vụ "${position}" của người lập không có chân ký trong biên bản này.`
    : 'Không gửi duyệt được: người lập không có chân ký trong biên bản này.';
}

/** Dòng tiêu đề khối của popup Xem trước (md 08 dòng 127; prototype `hoso-preview-section-title` của #modalVtStPreview). */
export const QUALITY_VT_PREVIEW_SECTION_TITLE = 'XEM TRƯỚC BIÊN BẢN ĐỐI CHIẾU CÁC CHỈ TIÊU CHẤT LƯỢNG';

/** Popup "Gửi duyệt — Ký số" (prototype shared/ky-so-gui-duyet.js): người lập ký chân 1 khi gửi duyệt trong hệ thống. */
export const QUALITY_VT_SUBMIT_SIGN_TITLE = 'Gửi duyệt — Ký số';
export const QUALITY_VT_SUBMIT_SIGN_HINT = 'Vui lòng nhập mã PIN để ký số trước khi gửi duyệt.';
export const QUALITY_VT_SUBMIT_SIGN_CONFIRM = 'Ký số và gửi duyệt';

/** Kết quả phê duyệt theo trạng thái BE trả về: ký đủ ⇒ Đã duyệt; còn chân chưa ký ⇒ vẫn Chờ duyệt (md 08 "Ký số và phê duyệt"). */
export function qualityVtApproveMessage(approvedStatus: boolean): string {
  return approvedStatus
    ? 'Đã ký đủ chân ký — biên bản chuyển trạng thái Đã duyệt.'
    : 'Đã ký số — còn chân ký chờ ký, biên bản vẫn ở trạng thái Chờ duyệt.';
}

export function qualityKind(doc: Pick<DocType, 'rules'> | null | undefined): QualityKind | null {
  const rule = doc?.rules?.find((r) => r.status !== 0 && r.ruleKind === 'QUALITY_POLICY');
  try {
    const kind = JSON.parse(rule?.ruleParam ?? '{}').kind;
    return kind === 'HANDOVER' || kind === 'LAB' ? kind : null;
  } catch { return null; }
}

export function enteredQualityCriterion(row: Record<string, any>): boolean {
  return ['CRITERIA_NAME', 'CRITERIA_VALUE', 'CRITERIA_RESULT'].some((k) => String(row[k] ?? '').trim() !== '');
}

export function summarizeQuality(rows: QualityRows, basis: unknown) {
  const standard = basis === 'STANDARD';
  const selected = (standard ? ['CRITERIA'] : ['CRITERIA_SENSORY', 'CRITERIA_TECH'])
    .flatMap((k) => rows[k] ?? []).filter((r) => standard || enteredQualityCriterion(r));
  const done = selected.filter((r) => ['0', '1'].includes(String(r['CRITERIA_RESULT'] ?? ''))).length;
  const failed = selected.filter((r) => String(r['CRITERIA_RESULT']) === '1').length;
  return { total: selected.length, done, passed: done - failed, failed, result: qualityResult(done, failed) };
}

/** Kết luận chung: chưa chấm tiêu chí nào thì để trống; có tiêu chí không đạt thì '1', còn lại '0'. */
function qualityResult(done: number, failed: number): string {
  if (done === 0) {
    return '';
  }
  return failed ? '1' : '0';
}

export function sensoryQualityCell(kind: QualityKind | null, grid: string, key: string, row: Record<string, any>): boolean {
  const text = `${row['TEST_METHOD'] ?? ''} ${row['CRITERIA_GROUP'] ?? ''}`.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  return kind === 'LAB' && grid === 'CRITERIA' && key === 'CRITERIA_VALUE' && text.includes('cam quan');
}

/**
 * Phiếu kiểm tra chất lượng (md 02 dòng 81, Bảng chỉ tiêu theo Hợp đồng): mỗi khung Chỉ tiêu cảm quan / Chỉ tiêu kỹ thuật có
 * sẵn 1 dòng trống, xoá dòng cuối còn lại 1 dòng trống — như Phiếu kiểm nghiệm (LAB). Chỉ gắn riêng các mã này.
 */
export const QUALITY_BLANK_CRITERIA_DOC_CODES: readonly string[] = ['PKTCL'];
const BLANK_CRITERIA_GRIDS: readonly string[] = ['CRITERIA_SENSORY', 'CRITERIA_TECH'];

export function qualityBlankGrid(kind: QualityKind | null, grid: string, docCode?: string | null): boolean {
  const blankCriteriaDoc = !!docCode && QUALITY_BLANK_CRITERIA_DOC_CODES.includes(docCode.trim().toUpperCase());
  return kind === 'HANDOVER' && ['RECEIVER_REPS', 'WAREHOUSE_REPS', 'DELIVERER_REPS', 'ATTACH_DOC'].includes(grid)
    || (kind === 'LAB' || blankCriteriaDoc) && BLANK_CRITERIA_GRIDS.includes(grid);
}

/** Ô số của Biên bản bàn giao hồ sơ có phần thập phân (tối đa 2 chữ số): Khối lượng mỗi mẫu. */
export const HANDOVER_DECIMAL_FIELDS: ReadonlySet<string> = new Set(['BBBGHS_SAMPLE_WEIGHT']);

/**
 * Lọc giá trị gõ vào ô số (MD): ô nguyên chỉ giữ chữ số; ô thập phân giữ chữ số + MỘT dấu `,`/`.` và tối đa
 * `decimals` chữ số sau dấu. Trả nguyên chuỗi khi đã hợp lệ (để không ghi lại ô khi không cần).
 */
export function cleanNumberInput(raw: unknown, decimals = 0): string {
  const text = scalarText(raw);
  if (decimals <= 0) {
    return text.replace(/\D/g, '');
  }
  const kept = text.replace(/[^0-9.,]/g, '');
  const sep = kept.search(/[.,]/);
  if (sep < 0) {
    return kept;
  }
  const head = kept.slice(0, sep);
  const tail = kept.slice(sep + 1).replace(/[.,]/g, '').slice(0, decimals);
  return `${head}${kept[sep]}${tail}`;
}

/**
 * Phiếu kiểm nghiệm: ô ẩn tự điền theo Biên bản lấy mẫu đã chọn → ô người dùng chọn nhận giá trị đó (DTNN_2026_PM-778).
 * Ô ẩn khai ở cấu hình (DOC_TYPE_FIELD của PKNCL, DEPENDS_ON SAMPLING_MINUTES_NO).
 */
export const LAB_SAMPLING_MINUTES_COPY: Readonly<Record<string, string>> = {
  SAMPLING_MINUTES_LOCATION_ID: 'QUALITY_LOCATION_ID',
  SAMPLING_MINUTES_DECISION_NO: 'DECISION_NO',
};

/** Câu báo ô Địa điểm bảo quản chưa chọn tới Lô của Phiếu kiểm nghiệm (DTNN_2026_PM-743). */
export const LAB_LOCATION_ERROR = 'Vui lòng chọn đủ Điểm kho dự trữ, Kho, Ngăn, Lô.';

/**
 * Lỗi của ô Đơn vị/vị trí lưu kho theo cấp còn thiếu (MD); `null` = đã chọn đến Lô. Ngăn không bắt buộc.
 * Phiếu kiểm nghiệm (LAB) báo một câu chung "chọn đủ" thay vì từng cấp.
 */
export function qualityLocationError(values: Record<string, unknown>, kind: QualityKind | null = null): string | null {
  const missing = (k: string) => scalarText(values[k]).trim() === '';
  if (kind === 'LAB') {
    return qualityLocationComplete(values) ? null : LAB_LOCATION_ERROR;
  }
  if (missing('WAREHOUSE_ID')) {
    return 'Vui lòng chọn Điểm kho.';
  }
  if (missing('STOREHOUSE_ID')) {
    return 'Vui lòng chọn Kho.';
  }
  return missing('LOT_ID') ? 'Vui lòng chọn Lô kho.' : null;
}

/** Ngăn (COMPARTMENT_ID) is optional: some warehouses place lots directly under the building. */
export function qualityLocationComplete(values: Record<string, unknown>): boolean {
  return ['WAREHOUSE_ID', 'STOREHOUSE_ID', 'LOT_ID'].every((k) => scalarText(values[k]).trim() !== '');
}

/**
 * Phiếu kiểm tra chất lượng (md 02 — Validate): lỗi hiện dưới ô (cả ô tự điền bị khoá), không toast, cuộn tới ô lỗi đầu
 * tiên; ô Địa điểm bảo quản chưa đủ 4 cấp thì chặn lưu trước mọi kiểm tra khác. Chỉ gắn riêng các mã này.
 */
export const QUALITY_INLINE_ERROR_DOC_CODES: readonly string[] = ['PKTCL'];
export const QUALITY_LOCATION_FIELD = 'QUALITY_LOCATION_ID';
export const QUALITY_LOCATION_FULL_MESSAGE = 'Vui lòng chọn đủ Điểm kho, Nhà kho, Ngăn kho, Lô kho.';

export function qualityInlineErrorsApply(docCode: string | null | undefined): boolean {
  return !!docCode && QUALITY_INLINE_ERROR_DOC_CODES.includes(docCode.trim().toUpperCase());
}

/** Đã chọn đủ 4 cấp Điểm kho → Nhà kho → Ngăn kho → Lô kho (md 02 bắt buộc cả Ngăn kho). */
export function qualityLocationFullyChosen(values: Record<string, unknown>): boolean {
  return ['WAREHOUSE_ID', 'STOREHOUSE_ID', 'COMPARTMENT_ID', 'LOT_ID'].every((k) => scalarText(values[k]).trim() !== '');
}
