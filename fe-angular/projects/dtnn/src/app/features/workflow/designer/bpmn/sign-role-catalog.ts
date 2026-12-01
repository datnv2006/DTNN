import { signal } from '@angular/core';
import { dt } from './designer-i18n';
import { SIGN_ROLE_OPTIONS } from './step-config';

/** Loại AP_DOMAIN chứa danh mục vai ký — TYPE trùng tên cột `SIGN_ROLE` (quy ước AP_DOMAIN.TYPE). */
export const SIGN_ROLE_DOMAIN_TYPE = 'SIGN_ROLE';

export interface SignRoleOption {
  value: string;
  label: string;
}

/**
 * Danh mục vai ký nạp từ AP_DOMAIN `TYPE = SIGN_ROLE` (hanx chốt 06/10: admin thêm vai mới không cần sửa
 * code). `TaskConfigPanelComponent` nạp một lần khi mở designer.
 *
 * Để ở mức module (signal) chứ không trong component: panel thuộc tính bên phải là preact của
 * properties-panel, nằm ngoài cây Angular, cũng cần tên vai để hiển thị — cùng lý do với `designer-i18n.ts`.
 * Rỗng (chưa nạp xong / chưa seed / lỗi API) ⇒ dùng {@link SIGN_ROLE_OPTIONS} cứng làm dự phòng.
 */
export const signRoleCatalog = signal<SignRoleOption[]>([]);

/** Danh sách đang dùng: AP_DOMAIN nếu có, không thì bản cứng dịch qua i18n. */
export function signRoleOptions(): SignRoleOption[] {
  const loaded = signRoleCatalog();
  return loaded.length ? loaded : SIGN_ROLE_OPTIONS.map((o) => ({ value: o.value, label: dt(o.labelKey) }));
}

/** Tên hiển thị của 1 mã vai ký; không có trong danh mục thì trả chính mã (KHÔNG đoán). */
export function signRoleLabel(code: string): string {
  if (!code) {
    return '—';
  }
  return signRoleOptions().find((o) => o.value === code)?.label ?? code;
}
