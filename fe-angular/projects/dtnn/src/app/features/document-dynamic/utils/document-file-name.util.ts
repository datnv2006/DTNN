/** Tên tệp "Xuất danh sách" và tên tệp văn bản tải về — chỉ xử lý chuỗi, không đụng DOM. */

/** Bỏ dấu tiếng Việt (NFD không tách được đ/Đ nên thay riêng), mỗi cụm ký tự ngoài chữ-số thành một dấu `-`, in hoa. */
const toFileSlug = (value: string): string =>
  value
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .replace(/[^A-Za-z0-9]+/g, '-')
    // Bước trên đã gộp mỗi cụm thành đúng một '-' ⇒ chỉ còn tối đa một '-' ở đầu và ở cuối
    .replaceAll(/^-|-$/g, '')
    .toUpperCase();

/** `YYYY-MM-DD` theo giờ địa phương (`toISOString()` là giờ UTC nên lệch ngày lúc sáng sớm ở Việt Nam). */
const toLocalDate = (date: Date): string =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;

/**
 * `DANH-SACH-<TÊN KHÔNG DẤU>-<YYYY-MM-DD>.xlsx` — như các màn xuất danh sách khác, tên kèm ngày xuất. Không có tên thì dùng `CHUNG-TU`.
 * `withDate = false` bỏ phần ngày cho màn mà md quy định tên cố định (vd md 08 QLCL: `DANH-SACH-BIEN-BAN-DOI-CHIEU-CAC-CHI-TIEU-CHAT-LUONG.xlsx`).
 */
export function exportListFileName(label?: string | null, today: Date = new Date(), withDate = true): string {
  const name = `DANH-SACH-${toFileSlug(label ?? '') || 'CHUNG-TU'}`;
  return withDate ? `${name}-${toLocalDate(today)}.xlsx` : `${name}.xlsx`;
}

const WORD_DOCX_TYPE = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document';

/** Đuôi tệp theo loại nội dung BE trả về; loại lạ rơi về `pdf` — định dạng xuất mặc định của mẫu in. */
export function fileExtensionOf(mimeType?: string | null): string {
  const type = (mimeType ?? '').split(';')[0].trim().toLowerCase();
  switch (type) {
    case WORD_DOCX_TYPE:
      return 'docx';
    case 'application/msword':
      return 'doc';
    default:
      return 'pdf';
  }
}

/** Tên tệp văn bản tải về: tên gốc (bỏ ký tự không hợp lệ) + đuôi theo loại nội dung. */
export function documentFileName(baseName: string, mimeType?: string | null): string {
  const base = baseName.trim().replace(/[\\/:*?"<>|]+/g, '_') || 'chung-tu';
  return `${base}.${fileExtensionOf(mimeType)}`;
}

/**
 * Chứng từ phê duyệt bằng hộp xác nhận, KHÔNG ký số: Báo cáo kết quả chiều xuất (bao-cao-ket-qua.md §5). Khớp cấu hình BE
 * `doc-approval.pin-exempt-doc-types` (mặc định BCKQ, chỉ chiều xuất).
 */
export function approvesWithoutPin(direction: string | null | undefined, docTypeCode: string | null | undefined): boolean {
  return (direction ?? '').trim().toLowerCase() === 'export' && (docTypeCode ?? '').trim().toUpperCase() === 'BCKQ';
}

/** Loại chứng từ Xuất hàng theo serial — Tải xuống của dòng là file serial đã lưu, không phải bản in. */
export function isSerialVoucher(docTypeCode?: string | null): boolean {
  return (docTypeCode ?? '').trim().toUpperCase() === 'XHTT';
}

/** `serial-{số phiếu serial}.xlsx`; ký tự không dùng được trong tên tệp (vd "/" của 01/2026/XTT-CCDTST) đổi thành "-". */
export function serialFileName(docNo: string): string {
  const base = docNo.trim().replace(/[/:*?"<>|]+/g, '-') || 'phieu';
  return `serial-${base}.xlsx`;
}
