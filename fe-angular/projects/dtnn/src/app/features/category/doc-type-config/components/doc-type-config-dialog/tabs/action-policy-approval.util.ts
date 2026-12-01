/** Hình thức ký/duyệt khai trong `RULE_PARAM` của rule ACTION_POLICY (`approvalMethods` / `defaultApprovalMethod`). */
export const APPROVAL_METHOD_OPTIONS = [
  { value: 'SIM', label: 'Ký số SIM' },
  { value: 'USB', label: 'USB Token' },
  { value: 'REMOTE', label: 'Hệ thống ký số' },
  { value: 'EXTERNAL', label: 'Duyệt bên ngoài (tải file đã ký)' },
] as const;

/** Hình thức ký TRONG hệ thống — chỉ những loại này làm được "Mặc định". */
const INTERNAL_METHODS: ReadonlySet<string> = new Set(['SIM', 'USB', 'REMOTE']);

export interface ApprovalPolicyView {
  methods: string[];
  defaultMethod: string;
}

const parseObject = (param: string | null | undefined): Record<string, unknown> | null => {
  if (!param?.trim()) {
    return {};
  }
  try {
    const value: unknown = JSON.parse(param);
    return value && typeof value === 'object' && !Array.isArray(value) ? (value as Record<string, unknown>) : null;
  } catch {
    return null;
  }
};

/** `null` khi `RULE_PARAM` không phải JSON object — form có cấu trúc không được ghi đè. */
export function readApprovalPolicy(param: string | null | undefined): ApprovalPolicyView | null {
  const json = parseObject(param);
  if (!json) {
    return null;
  }
  const methods = Array.isArray(json['approvalMethods'])
    ? json['approvalMethods'].filter((m): m is string => typeof m === 'string')
    : [];
  const def = json['defaultApprovalMethod'];
  return { methods, defaultMethod: typeof def === 'string' ? def : '' };
}

/** Giá trị "Mặc định" chọn được: các hình thức ký trong hệ thống đã tick. */
export const defaultChoices = (methods: readonly string[]): string[] => methods.filter((m) => INTERNAL_METHODS.has(m));

/**
 * Ghi 2 khoá vào `RULE_PARAM`, giữ nguyên khoá khác (editRejected, previewFields…). Không tick gì ⇒ bỏ cả 2 khoá.
 * "Mặc định" trống hoặc không còn thuộc danh sách đã tick ⇒ TỰ lấy hình thức ký trong hệ thống đầu tiên còn tick (hanx
 * 27/10); chỉ tick EXTERNAL ⇒ không có mặc định. Danh sách theo thứ tự bảng chuẩn cho JSON ổn định.
 */
export function writeApprovalPolicy(param: string | null | undefined, methods: readonly string[], def: string): string {
  const json = parseObject(param) ?? {};
  const ordered = APPROVAL_METHOD_OPTIONS.map((o) => o.value as string).filter((m) => methods.includes(m));
  delete json['approvalMethods'];
  delete json['defaultApprovalMethod'];
  if (ordered.length) {
    json['approvalMethods'] = ordered;
    const choices = defaultChoices(ordered);
    const chosen = def && choices.includes(def) ? def : choices[0];
    if (chosen) {
      json['defaultApprovalMethod'] = chosen;
    }
  }
  return JSON.stringify(json);
}
