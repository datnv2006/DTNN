/** Mã request cho loading/log — mỗi lời gọi API của màn một mã, tiền tố `DOC_REGISTER_`. */
export const DOC_REGISTER_REQUEST_ID = {
  SEARCH: 'DOC_REGISTER_SEARCH',
  BY_ID: 'DOC_REGISTER_BY_ID',
  CREATE: 'DOC_REGISTER_CREATE',
  UPDATE: 'DOC_REGISTER_UPDATE',
  DELETE: 'DOC_REGISTER_DELETE',
  TREE: 'DOC_REGISTER_TREE',
  OPTIONS: 'DOC_REGISTER_OPTIONS',
  EXPORT: 'DOC_REGISTER_EXPORT',
  IMPORT_TEMPLATE: 'DOC_REGISTER_IMPORT_TEMPLATE',
  IMPORT: 'DOC_REGISTER_IMPORT',
  UPLOAD_DOCUMENT: 'DOC_REGISTER_UPLOAD_DOCUMENT',
  DELETE_DOCUMENT: 'DOC_REGISTER_DELETE_DOCUMENT',
} as const;

/** `DOCUMENT.DOCUMENT_TYPE` ghi lúc upload tệp đính kèm — để nhận ra tài liệu thuộc màn này. */
export const DOC_REGISTER_DOCUMENT_TYPE = 'DOC_REGISTER';

/**
 * Tên file tải về — md dòng 63: tên danh sách của màn, tiếng Việt không dấu, nối bằng `-`. Trùng với
 * `Content-Disposition` backend đặt; FE tự đặt tên vì lưu qua Blob không đọc được header đó.
 */
export const DOC_REGISTER_EXPORT_FILE_NAME = 'Quan-ly-chung-thu.xlsx';

/**
 * Giá trị giả cho ô danh mục mà bản ghi chỉ có CHỮ (nhập từ file, chữ không khớp danh mục — md "Nhập từ file": lưu
 * nguyên giá trị). Ô chọn hiện đúng chữ đã lưu (md dòng 135); lưu lại thì gửi khóa `null` + chữ đó để backend giữ nguyên.
 */
export const DOC_REGISTER_SAVED_TEXT_ID = -1;
export const DOC_REGISTER_SAVED_TEXT_CODE = '__SAVED_TEXT__';

/** Tên file mẫu nhập — đúng `TEMPLATE_FILE_NAME` của `DocRegisterController`. */
export const DOC_REGISTER_TEMPLATE_FILE_NAME = 'tra-cuu-chung-tu_mau.xlsx';

/** Độ dài tối đa theo md (ký tự): Số chứng thư 50, Địa điểm giám định 200, Gói thầu 60; Tên tài liệu theo `DocumentReq` (500). */
export const DOC_REGISTER_MAX_LENGTH = {
  docNo: 50,
  inspectionPlace: 200,
  bidPackage: 60,
  documentName: 500,
} as const;

/** md "Nhập từ file": chỉ nhận file Excel `.xlsx`, `.xls`. */
export const DOC_REGISTER_IMPORT_ACCEPT = '.xlsx,.xls';

/** Dung lượng tối đa file nhập (MB) — khớp `DocRegisterServiceImpl.MAX_IMPORT_BYTES` (5 MB); quá thì backend từ chối cả file. */
export const DOC_REGISTER_IMPORT_MAX_SIZE_MB = 5;

export const DOC_REGISTER_FORM_DIALOG_WIDTH = '900px';
export const DOC_REGISTER_IMPORT_DIALOG_WIDTH = '560px';
/** Popup "Xem tài liệu" mở chồng lên popup Thêm/Sửa/Xem — rộng hơn để khung PDF đọc được (prototype: 960px). */
export const DOC_REGISTER_FILE_PREVIEW_DIALOG_WIDTH = '960px';

/** Chữ hiện thay giá trị rỗng trên lưới / ô chỉ đọc (md: thiếu ngày hiện `—`). */
export const DOC_REGISTER_EMPTY = '—';
