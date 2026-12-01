import type { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';
import { formatDate, toApiDate } from '@utils/format-date';
import { MINISTRY_NUMBER_MAX } from './ministry.const';

const startOfDay = (d: Date): Date => new Date(d.getFullYear(), d.getMonth(), d.getDate());

/** Ngày nhập/xuất hợp lệ: [hôm nay − N, hôm nay] (md, N lấy từ tham số hệ thống). */
export const dateWindow = (validDays: number, now: Date = new Date()): { min: Date; max: Date } => {
  const max = startOfDay(now);
  const min = new Date(max);
  min.setDate(min.getDate() - validDays);
  return { min, max };
};

const show = (d: Date): string => formatDate(toApiDate(d));

/**
 * Hai lỗi riêng theo md: tương lai → `futureDate`, cũ hơn N ngày → `pastWindow`.
 * Câu chữ ở `VALIDATION.futureDate` / `VALIDATION.pastWindow` (đủ `{{max}}`, `{{min}}`, `{{days}}`).
 * `getWindow` đọc N lúc kiểm (tham số có thể về sau khi form đã dựng).
 */
export const dateWindowValidator =
  (getWindow: () => { min: Date; max: Date; days: number }): ValidatorFn =>
  (control: AbstractControl): ValidationErrors | null => {
    const value = control.value as Date | null;
    if (!value) {
      return null;
    }
    const { min, max, days } = getWindow();
    const day = startOfDay(value).getTime();
    if (day > max.getTime()) {
      return { futureDate: { max: show(max) } };
    }
    if (day < min.getTime()) {
      return { pastWindow: { min: show(min), max: show(max), days } };
    }
    return null;
  };

/** Số lượng / Đơn giá phải > 0 (md: Đơn giá cũng > 0, kể cả hàng cấp không thu tiền). */
export const positiveValidator: ValidatorFn = (control) => {
  const v = control.value as number | null;
  return v !== null && v !== undefined && Number(v) <= 0 ? { positive: true } : null;
};

/**
 * Giá trị = Số lượng × Đơn giá, nhân trên số NGUYÊN (cắt phần lẻ, kẹp trong [0, 99.999.999]) bằng BigInt
 * để khỏi sai số dấu phẩy động. Tích tối đa ~10^16 nên vài giá trị sát trần vượt 2^53 và có thể lệch
 * 1 đơn vị khi hiển thị; BE luôn tính lại khi Lưu. Thiếu một vế → `null` (ô Giá trị để trống).
 */
export const calcAmount = (qty: number | null | undefined, unitPrice: number | null | undefined): number | null => {
  if (qty == null || unitPrice == null || !Number.isFinite(qty) || !Number.isFinite(unitPrice)) {
    return null;
  }
  const q = Math.min(Math.max(Math.trunc(qty), 0), MINISTRY_NUMBER_MAX);
  const p = Math.min(Math.max(Math.trunc(unitPrice), 0), MINISTRY_NUMBER_MAX);
  return Number(BigInt(q) * BigInt(p));
};

export const extensionOf = (fileName: string): string => fileName.split('.').pop()?.toLowerCase() ?? '';

export const base64ToBlob = (base64: string, type: string): Blob => {
  const bytes = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
  return new Blob([bytes], { type });
};
