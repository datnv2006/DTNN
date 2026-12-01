/** Hình thức ký số trong hệ thống. USB luôn bị BE lọc bỏ (chưa có bản cài đặt) nhưng vẫn là giá trị hợp lệ của khoá cấu hình. */
export type SignMethod = 'SIM' | 'USB' | 'REMOTE';

/** `EXT_SYSTEM`: loại có QLVB (`EXT_SIGN_ENDPOINT`) — chỉ một lựa chọn, form không hỏi hình thức. */
export type SubmitMode = 'INTERNAL' | 'EXTERNAL' | 'EXT_SYSTEM';

/** `GET /config-engine/api/business-minutes/approval-methods` — hình thức form được HIỆN cho chứng từ. */
export interface DocApprovalMethods {
  submitModes: SubmitMode[];
  signMethods: SignMethod[];
  defaultSignMethod: SignMethod | null;
  pinOnWeb: boolean;
}

/** Nhãn "Loại chữ ký số". */
export const SIGN_METHOD_LABEL: Record<SignMethod, string> = {
  SIM: 'Ký số SIM',
  USB: 'USB Token',
  REMOTE: 'Hệ thống ký số',
};

export const NO_APPROVAL_METHOD_MESSAGE = 'Chứng từ chưa có hình thức ký/duyệt khả dụng, liên hệ quản trị cấu hình.';

const SIGN_METHODS: readonly string[] = ['SIM', 'USB', 'REMOTE'];
const SUBMIT_MODES: readonly string[] = ['INTERNAL', 'EXTERNAL', 'EXT_SYSTEM'];

const pick = <T extends string>(value: unknown, allowed: readonly string[]): T[] =>
  Array.isArray(value) ? (value.filter((v) => typeof v === 'string' && allowed.includes(v)) as T[]) : [];

/**
 * Chuẩn hoá phản hồi: chấp nhận envelope `{data:…}` lẫn dữ liệu trần; `defaultSignMethod` thiếu = `null`;
 * giá trị lạ bị bỏ. Không đoán gì thêm — thiếu mảng = rỗng.
 */
export function toApprovalMethods(raw: unknown): DocApprovalMethods {
  const outer = raw as { data?: unknown } | null;
  const body = (outer && typeof outer.data === 'object' && outer.data !== null ? outer.data : raw) as Record<
    string,
    unknown
  > | null;
  const signMethods = pick<SignMethod>(body?.['signMethods'], SIGN_METHODS);
  const fallback = body?.['defaultSignMethod'];
  return {
    submitModes: pick<SubmitMode>(body?.['submitModes'], SUBMIT_MODES),
    signMethods,
    defaultSignMethod:
      typeof fallback === 'string' && signMethods.includes(fallback as SignMethod) ? (fallback as SignMethod) : null,
    pinOnWeb: body?.['pinOnWeb'] === true,
  };
}
