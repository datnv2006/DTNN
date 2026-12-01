/**
 * Cột "Người ký" của bảng thành phần (md QLCL: bảng Đại diện Điểm kho — MỖI CHỨC VỤ 1 NGƯỜI KÝ): tick người khác cùng
 * chức vụ thì bỏ tick người trước, chọn người đầu tiên của chức vụ thì tự tick, chức vụ có người mà chưa tick thì báo lỗi.
 *
 * "Chức vụ" ở đây là VAI KÝ (SYNC_POSITION.SIGN_ROLE) chứ không phải tên chức vụ — "Trưởng điểm kho" / "Phó trưởng điểm kho"
 * cùng một vai. Vai của người được chọn nằm ở cột ẩn {@link SIGNER_GROUP_KEY} (nguồn SQL theo Họ tên).
 *
 * Chỉ bật cho lưới có ĐỦ cả hai cột {@link SIGNER_TICK_KEY} và {@link SIGNER_GROUP_KEY} (hiện chỉ bảng Đại diện Điểm kho của
 * BBLM). Lưới khác — kể cả lưới có luật `SUM(...) <= 1` — giữ nguyên cách chạy cũ (`isSingleCheckRuleFor`).
 */

import { scalarText } from '@utils/scalar-text';

export const SIGNER_TICK_KEY = 'IS_SIGNER';
export const SIGNER_GROUP_KEY = 'MEMBER_SIGN_ROLE';
const SIGNER_NAME_KEY = 'MEMBER_NAME';
const SIGNER_POSITION_KEY = 'MEMBER_POSITION';

type Row = Record<string, unknown>;

function text(v: unknown): string {
  return scalarText(v).trim();
}

function isTicked(v: unknown): boolean {
  return v === true || v === 1 || ['1', 'TRUE'].includes(text(v).toUpperCase());
}

/** Lưới có cột tick Người ký VÀ cột ẩn vai ký ⇒ áp quy tắc "mỗi chức vụ 1 người ký". */
export function isSignerGroupGrid(cols: ReadonlyArray<{ fieldKey?: string | null }> | null | undefined): boolean {
  const keys = new Set((cols ?? []).map((c) => (c.fieldKey ?? '').toUpperCase()));
  return keys.has(SIGNER_TICK_KEY) && keys.has(SIGNER_GROUP_KEY);
}

/** Vai ký của dòng; trống khi chưa chọn người hoặc chức vụ của người đó không khai vai ký. */
function groupOf(row: Row): string {
  return text(row[SIGNER_GROUP_KEY]).toUpperCase();
}

/** Tick `row` ⇒ bỏ tick mọi dòng KHÁC cùng vai (dòng chưa có vai không thuộc nhóm nào nên không bị đụng). */
export function untickOthersInGroup(rows: readonly Row[], row: Row): void {
  const group = groupOf(row);
  if (!group) {
    return;
  }
  for (const other of rows) {
    if (other !== row && groupOf(other) === group && isTicked(other[SIGNER_TICK_KEY])) {
      other[SIGNER_TICK_KEY] = '0';
    }
  }
}

/** Dòng vừa được chọn người: nếu vai của họ chưa có ai tick thì tick luôn (người đầu tiên của chức vụ). Trả `true` khi tick. */
export function tickIfFirstOfGroup(rows: readonly Row[], row: Row): boolean {
  const group = groupOf(row);
  if (!(group && text(row[SIGNER_NAME_KEY])) || isTicked(row[SIGNER_TICK_KEY])) {
    return false;
  }
  if (rows.some((other) => other !== row && groupOf(other) === group && isTicked(other[SIGNER_TICK_KEY]))) {
    return false;
  }
  row[SIGNER_TICK_KEY] = '1';
  return true;
}

/** Tên chức vụ (như hiển thị ở cột Chức vụ) của các vai có người trong bảng mà chưa ai được tick, theo thứ tự xuất hiện. */
export function groupsMissingSigner(rows: readonly Row[]): string[] {
  const seen = new Map<string, { label: string; ticked: boolean }>();
  for (const row of rows) {
    const group = groupOf(row);
    if (!(group && text(row[SIGNER_NAME_KEY]))) {
      continue;
    }
    const entry = seen.get(group) ?? { label: text(row[SIGNER_POSITION_KEY]) || group, ticked: false };
    entry.ticked = entry.ticked || isTicked(row[SIGNER_TICK_KEY]);
    seen.set(group, entry);
  }
  return [...seen.values()].filter((e) => !e.ticked).map((e) => e.label);
}

// ===== Chế độ "chỉ loại trừ" (BBBGM: Bên bàn giao mẫu / Bên thử nghiệm) ===========================================
//
// md BBBGM: "Mỗi Chức vụ / Chức danh trong bảng chỉ 1 người ký (tick dòng này → bỏ tick dòng khác cùng chức vụ); dòng chưa có Họ tên không
// tick được" — KHÔNG tự tick người đầu, KHÔNG bắt buộc mỗi chức vụ phải có người ký (khác BBLM). Bật bằng cột ẩn
// {@link SIGNER_EXCLUSIVE_GROUP_KEY}: có giá trị (vai ký tính từ Họ tên) thì nhóm theo giá trị đó, không có (vd Chức danh nhập tay
// của Bên thử nghiệm) thì nhóm theo chữ ở cột Chức vụ / Chức danh (không phân biệt hoa thường, bỏ khoảng trắng thừa).

export const SIGNER_EXCLUSIVE_GROUP_KEY = 'MEMBER_SIGN_GROUP';

/** Lưới có cột tick Người ký VÀ cột ẩn nhóm "chỉ loại trừ" (và không phải lưới chế độ đầy đủ). */
export function isSignerExclusiveGrid(cols: ReadonlyArray<{ fieldKey?: string | null }> | null | undefined): boolean {
  const keys = new Set((cols ?? []).map((c) => (c.fieldKey ?? '').toUpperCase()));
  return keys.has(SIGNER_TICK_KEY) && keys.has(SIGNER_EXCLUSIVE_GROUP_KEY) && !keys.has(SIGNER_GROUP_KEY);
}

function exclusiveGroupOf(row: Row): string {
  const explicit = text(row[SIGNER_EXCLUSIVE_GROUP_KEY]);
  return (explicit || text(row[SIGNER_POSITION_KEY])).replace(/\s+/g, ' ').toUpperCase();
}

/** Tick `row` ⇒ bỏ tick mọi dòng KHÁC cùng nhóm; dòng chưa có chức vụ / chức danh không thuộc nhóm nào. */
export function untickOthersInExclusiveGroup(rows: readonly Row[], row: Row): void {
  const group = exclusiveGroupOf(row);
  if (!group) {
    return;
  }
  for (const other of rows) {
    if (other !== row && exclusiveGroupOf(other) === group && isTicked(other[SIGNER_TICK_KEY])) {
      other[SIGNER_TICK_KEY] = '0';
    }
  }
}

/** Thông báo md: "Vui lòng chọn Người ký cho chức vụ <chức vụ> ở bảng <tên bảng> (mỗi chức vụ 1 người ký)." */
export function missingSignerMessage(position: string, gridName: string): string {
  const table = gridName.replace(/^\s*\d+\s*[.)]\s*/, '').trim();
  return `Vui lòng chọn Người ký cho chức vụ ${position} ở bảng ${table} (mỗi chức vụ 1 người ký).`;
}
