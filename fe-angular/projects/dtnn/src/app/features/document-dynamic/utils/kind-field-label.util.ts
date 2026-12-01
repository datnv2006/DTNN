/**
 * Nhãn ô đổi theo Loại kiểm tra (md QLCL: Trước khi xuất kho đổi nhãn ô quyết định thành "Số quyết định xuất"). Nhãn ô là một chuỗi cố
 * định trong cấu hình nên không biểu diễn được "nhãn theo loại" — bật riêng theo mã chứng từ + khoá ô; chứng từ khác không đổi.
 * Thêm mã vào {@link KIND_FIELD_LABELS} khi chứng từ khác cần.
 */

/** Mã Loại kiểm tra Trước khi xuất kho (`INSPECTION_KIND_LT` / `INSPECTION_KIND_VT`). */
export const INSPECTION_KIND_EXPORT = '4';

const EXPORT_DECISION_LABEL = 'Số quyết định xuất';

/** mã chứng từ → khoá ô → mã Loại kiểm tra → nhãn. */
export const KIND_FIELD_LABELS: Readonly<Record<string, Readonly<Record<string, Readonly<Record<string, string>>>>>> = {
  BBLM: { DECISION_NO: { [INSPECTION_KIND_EXPORT]: EXPORT_DECISION_LABEL } },
  BBBGM: { DECISION_NO: { [INSPECTION_KIND_EXPORT]: EXPORT_DECISION_LABEL } },
  BBLM_VT: { ORDER_NO: { [INSPECTION_KIND_EXPORT]: EXPORT_DECISION_LABEL } },
  BBBGM_VT: { ORDER_NO: { [INSPECTION_KIND_EXPORT]: EXPORT_DECISION_LABEL } },
  // BBKTNQ mang số QĐ ở DECISION_NO từ 28/10 (cấu hình DOC_TYPE_FIELD 4942) — khoá cũ ORDER_NO làm cây điền sẵn vào ô không có
  BBKTNQ: { DECISION_NO: { [INSPECTION_KIND_EXPORT]: EXPORT_DECISION_LABEL } },
};

/**
 * Ô mang Số quyết định của biên bản QLCL (ô đổi nhãn thành "Số quyết định xuất" ở Trước khi xuất kho): `DECISION_NO` ở Lương
 * thực · Muối (và BBKTNQ), `ORDER_NO` ở BB lấy mẫu / bàn giao mẫu Vật tư - thiết bị. Mã không khai báo ⇒ `null`.
 */
export function qualityDecisionFieldOf(docCode: string | null | undefined): string | null {
  const byField = KIND_FIELD_LABELS[(docCode ?? '').trim().toUpperCase()];
  return byField ? (Object.keys(byField)[0] ?? null) : null;
}

/** Nhãn của ô `fieldKey` ở chứng từ `docCode` khi Loại kiểm tra là `kind`; không khai báo thì giữ `baseLabel`. */
export function kindFieldLabel(
  docCode: string | null | undefined,
  fieldKey: string | null | undefined,
  kind: string | null | undefined,
  baseLabel: string,
): string {
  const byField = KIND_FIELD_LABELS[(docCode ?? '').trim().toUpperCase()];
  const label = byField?.[(fieldKey ?? '').trim()]?.[(kind ?? '').trim()];
  return label ?? baseLabel;
}
