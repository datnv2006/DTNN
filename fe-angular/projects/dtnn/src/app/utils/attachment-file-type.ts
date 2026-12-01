/**
 * Kiểm tra định dạng file đính kèm cho các màn Danh mục.
 *
 * Danh sách định dạng hợp lệ do BA chốt trong DTNN_2026_PM-134 (Danh mục loại hàng hóa)
 * và DTNN_2026_PM-151 (Danh mục thuộc tính hàng hóa VTTB):
 * .pdf, .doc, .docx, .xls, .xlsx, .png, .jpg, .jpeg
 *
 * Trước đây 2 màn nhận mọi định dạng (kể cả .csv) nên thêm mới vẫn thành công.
 */

/** Phần mở rộng được phép đính kèm (không kèm dấu chấm, chữ thường). */
export const ALLOWED_ATTACHMENT_EXTENSIONS = [
  'pdf',
  'doc',
  'docx',
  'xls',
  'xlsx',
  'png',
  'jpg',
  'jpeg',
] as const;

/** Giá trị cho thuộc tính accept của <input type="file"> — chặn ngay từ hộp thoại chọn file. */
export const ALLOWED_ATTACHMENT_ACCEPT = ALLOWED_ATTACHMENT_EXTENSIONS.map((ext) => `.${ext}`).join(',');

/** Dung lượng tối đa MỖI tệp đính kèm (MB) — quy tắc chung của BA (quy-tac-chung.md §File đính kèm). */
export const ATTACHMENT_MAX_SIZE_MB = 20;

/**
 * Số tệp đính kèm tối đa mỗi bản ghi. BA chỉ ghi "cho phép nhiều tệp", CHƯA chốt con số — tạm 10
 * (cùng mặc định `maxFiles` của app-upload trong core) để giao diện ghi rõ được giới hạn (DTNN_2026_PM-293).
 */
export const ATTACHMENT_MAX_FILES = 10;

/** Nhãn hiển thị trong thông báo lỗi, ví dụ: ".pdf, .doc, .docx, ...". */
export const ALLOWED_ATTACHMENT_LABEL = ALLOWED_ATTACHMENT_EXTENSIONS.map((ext) => `.${ext}`).join(', ');

/**
 * Lấy phần mở rộng của tên file (chữ thường, không kèm dấu chấm).
 * Trả về chuỗi rỗng nếu tên file không có phần mở rộng.
 */
export function getFileExtension(fileName: string | null | undefined): string {
  if (!fileName) {
    return '';
  }
  const lastDot = fileName.lastIndexOf('.');
  if (lastDot < 0 || lastDot === fileName.length - 1) {
    return '';
  }
  return fileName.slice(lastDot + 1).toLowerCase();
}

/**
 * true nếu file nằm trong danh sách định dạng được phép đính kèm.
 * Kiểm theo phần mở rộng thay vì MIME type: trình duyệt trả MIME rỗng hoặc
 * không nhất quán với .doc/.xls cũ, còn .csv lại nhận MIME của Excel.
 */
export function isAllowedAttachment(fileName: string | null | undefined): boolean {
  const ext = getFileExtension(fileName);
  return (ALLOWED_ATTACHMENT_EXTENSIONS as readonly string[]).includes(ext);
}
