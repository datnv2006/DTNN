/** Cách hiển thị một tệp trong popup "Xem tài liệu": PDF / ảnh xem trực tiếp, định dạng khác chỉ hiện thông tin + Tải xuống. */
export type QualityFilePreviewKind = 'pdf' | 'image' | 'other';

const PDF_MIME = 'application/pdf';

/**
 * Đuôi ảnh trình duyệt tự vẽ được → MIME. Backend trả `application/octet-stream` cho mọi tệp (đo 2026-09-24) nên phải tự gán
 * lại MIME theo đuôi, không thì khung PDF / thẻ ảnh không hiển thị.
 */
const IMAGE_MIME: ReadonlyMap<string, string> = new Map([
  ['png', 'image/png'],
  ['jpg', 'image/jpeg'],
  ['jpeg', 'image/jpeg'],
  ['gif', 'image/gif'],
  ['bmp', 'image/bmp'],
  ['webp', 'image/webp'],
]);

/** Đuôi tệp viết thường; tên không có đuôi (hoặc trống) trả chuỗi rỗng. */
export const fileExtension = (fileName: string | null | undefined): string => {
  const name = (fileName ?? '').trim();
  const dot = name.lastIndexOf('.');
  return dot < 0 ? '' : name.slice(dot + 1).toLowerCase();
};

export const previewKindOf = (fileName: string | null | undefined): QualityFilePreviewKind => {
  const extension = fileExtension(fileName);
  if (extension === 'pdf') {
    return 'pdf';
  }
  return IMAGE_MIME.has(extension) ? 'image' : 'other';
};

/** MIME gán lại cho tệp xem trực tiếp được; `null` = để nguyên (chỉ hiện thông tin + Tải xuống). */
export const previewMimeOf = (fileName: string | null | undefined): string | null => {
  const extension = fileExtension(fileName);
  return extension === 'pdf' ? PDF_MIME : (IMAGE_MIME.get(extension) ?? null);
};
