/**
 * "Vai ký riêng theo kho" — thuộc tính bước `signRoleByWarehouse` (flowable:property, giá trị JSON):
 * `[{"warehouseId":12,"signRole":"DEPUTY","scopeLevel":"BRANCH"}]`.
 *
 * Khớp ĐÚNG kho đã khai (BE không leo kho cha/con); mỗi kho tối đa 1 dòng/bước; kho không khai dùng vai mặc
 * định của bước. Tên thuộc tính + hình dạng JSON phải khớp `SignRoleByWarehouseParser` (bpm-service).
 */
export interface WarehouseSignRoleRow {
  /** `WAREHOUSE.WAREHOUSE_ID`; null = dòng mới chưa chọn kho. */
  warehouseId: number | null;
  /** Mã AP_DOMAIN `SIGN_ROLE`; '' = chưa chọn (không hợp lệ). */
  signRole: string;
  /** Như ô Cấp của bước; '' = trống. */
  scopeLevel: string;
}

export type WarehouseRowError = 'warehouseRequired' | 'warehouseDuplicate' | 'signRoleRequired';

/**
 * Đọc JSON thuộc tính → các dòng. Hỏng / không phải mảng ⇒ rỗng (không ném lỗi: mở file cũ phải được).
 * Dòng không phải object bị bỏ; `warehouseId` chấp nhận số hoặc chuỗi số (BE cũng vậy).
 */
export function parseSignRoleByWarehouse(raw: string | null | undefined): WarehouseSignRoleRow[] {
  if (!raw?.trim()) { return []; }
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    return [];
  }
  if (!Array.isArray(parsed)) { return []; }
  const rows: WarehouseSignRoleRow[] = [];
  for (const item of parsed) {
    if (!item || typeof item !== 'object') { continue; }
    const o = item as Record<string, unknown>;
    const id = Number(o['warehouseId']);
    rows.push({
      warehouseId: o['warehouseId'] !== null && o['warehouseId'] !== '' && Number.isFinite(id) ? id : null,
      signRole: typeof o['signRole'] === 'string' ? o['signRole'].trim() : '',
      scopeLevel: typeof o['scopeLevel'] === 'string' ? o['scopeLevel'].trim() : '',
    });
  }
  return rows;
}

/** Dòng → JSON để ghi; rỗng ⇒ '' (caller gỡ thuộc tính). `scopeLevel` trống ⇒ null, đúng hợp đồng BE. */
export function serializeSignRoleByWarehouse(rows: readonly WarehouseSignRoleRow[] | null | undefined): string {
  if (!rows?.length) { return ''; }
  return JSON.stringify(
    rows.map((r) => ({ warehouseId: r.warehouseId, signRole: r.signRole, scopeLevel: r.scopeLevel || null })),
  );
}

/** Lỗi theo từng dòng (cùng thứ tự `rows`); dòng hợp lệ ⇒ null. Trùng kho: các dòng SAU dòng đầu bị báo. */
export function validateWarehouseRows(rows: readonly WarehouseSignRoleRow[]): (WarehouseRowError | null)[] {
  const seen = new Set<number>();
  return rows.map((r) => {
    if (r.warehouseId === null || r.warehouseId === undefined) { return 'warehouseRequired'; }
    if (seen.has(r.warehouseId)) { return 'warehouseDuplicate'; }
    seen.add(r.warehouseId);
    return r.signRole.trim() ? null : 'signRoleRequired';
  });
}
