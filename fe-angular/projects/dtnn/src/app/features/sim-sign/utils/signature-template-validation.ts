import type { SignatureTemplateInput } from '../dto/sim-sign.dto';

export const IMAGE_MAX_BYTES = 500 * 1024;
export const IMAGE_TYPES: readonly string[] = ['image/png', 'image/jpeg'];
export const SIZE_MIN = 20;
export const SIZE_MAX = 1000;
export const NAME_MAX = 100;
export const CODE_MAX = 50;

/** Kiểm ảnh mẫu ở trình duyệt (server vẫn kiểm lại magic bytes): PNG/JPEG, ≤ 500 KB. */
export function validateTemplateImage(file: { type: string; size: number }): string | null {
  if (!IMAGE_TYPES.includes(file.type)) {
    return 'Chỉ chấp nhận ảnh PNG hoặc JPEG.';
  }
  if (file.size > IMAGE_MAX_BYTES) {
    return 'Ảnh vượt quá 500 KB.';
  }
  return null;
}

export interface TemplateFormValue {
  name: string;
  code: string;
  width: number | null;
  height: number | null;
  isDefault: boolean;
}

export type TemplateFormErrors = Partial<Record<'name' | 'code' | 'width' | 'height' | 'image', string>>;

const sizeError = (v: number | null): string | null =>
  v === null || (Number.isInteger(v) && v >= SIZE_MIN && v <= SIZE_MAX)
    ? null
    : `Nhập số nguyên từ ${SIZE_MIN} đến ${SIZE_MAX}.`;

/** Kiểm cả form mẫu chữ ký. `hasImage`: đã có ảnh (đang sửa) hoặc đã chọn ảnh mới. */
export function validateTemplateForm(value: TemplateFormValue, hasImage: boolean): TemplateFormErrors {
  const errors: TemplateFormErrors = {};
  const name = value.name.trim();
  if (!name) {
    errors.name = 'Vui lòng nhập tên mẫu.';
  } else if (name.length > NAME_MAX) {
    errors.name = `Tên mẫu tối đa ${NAME_MAX} ký tự.`;
  }
  if (value.code.trim().length > CODE_MAX) {
    errors.code = `Mã tối đa ${CODE_MAX} ký tự.`;
  }
  const width = sizeError(value.width);
  const height = sizeError(value.height);
  if (width) {
    errors.width = width;
  }
  if (height) {
    errors.height = height;
  }
  if (!hasImage) {
    errors.image = 'Vui lòng chọn ảnh chữ ký.';
  }
  return errors;
}

/** Phần `data` gửi lên: bỏ trống mã / kích thước thì không gửi ("trống = theo ảnh"). */
export function toTemplateInput(value: TemplateFormValue): SignatureTemplateInput {
  const code = value.code.trim();
  return {
    name: value.name.trim(),
    ...(code ? { code } : {}),
    ...(value.width !== null ? { width: value.width } : {}),
    ...(value.height !== null ? { height: value.height } : {}),
    isDefault: value.isDefault,
  };
}
