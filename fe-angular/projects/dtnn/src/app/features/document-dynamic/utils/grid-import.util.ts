/**
 * Nhập Excel cho lưới: đổi giá trị chữ trong tệp thành giá trị lưu của ô. Chỉ xử lý chuỗi, không đụng DOM.
 */
import { scalarText } from '@utils/scalar-text';

export interface ImportOption {
  label: string;
  value: unknown;
}

/** Bỏ dấu tiếng Việt, hạ chữ thường, gộp khoảng trắng — để "Kho Hà Nội" khớp "kho ha noi". */
export function normalizeImportText(text: unknown): string {
  let str: string;
  if (Array.isArray(text)) {
    str = text.join(',');
  } else if (text !== null && typeof text === 'object') {
    str = JSON.stringify(text);
  } else {
    str = scalarText(text); // null/undefined → rỗng
  }
  return str
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .toLowerCase()
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Khớp chữ trong tệp với một lựa chọn của ô chọn: theo GIÁ TRỊ lưu trước (tệp xuất từ hệ thống ghi mã), rồi theo tên hiển thị
 * không phân biệt dấu/hoa thường. Không khớp thì `undefined` — ô để trống thay vì lưu chữ không thuộc danh sách.
 */
export function matchImportOption(raw: string, options: readonly ImportOption[]): ImportOption | undefined {
  const text = raw.trim();
  if (!text) {
    return undefined;
  }
  const byValue = options.find((o) => String(o.value) === text);
  if (byValue) {
    return byValue;
  }
  const normalized = normalizeImportText(text);
  return options.find((o) => normalizeImportText(o.label) === normalized);
}

/** Ngày nhập tay dạng chữ `dd/MM/yyyy` trong Excel → `yyyy-MM-dd` như ô ngày trên form; dạng khác giữ nguyên. */
export function normalizeImportDate(raw: string): string {
  const m = /^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/.exec(raw.trim());
  if (!m) {
    return raw.trim();
  }
  return `${m[3]}-${m[2].padStart(2, '0')}-${m[1].padStart(2, '0')}`;
}
