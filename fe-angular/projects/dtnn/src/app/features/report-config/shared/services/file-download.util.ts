import { HttpResponse } from '@angular/common/http';

/**
 * Bóc tên file từ header `Content-Disposition` rồi lưu blob xuống máy.
 *
 * <p>Dùng chung cho màn *Xem/Xuất báo cáo* và *Lịch sử báo cáo* — cả hai gọi API trả BINARY.
 * `AppHttpApiService` truyền thẳng `options` xuống `HttpClient` và `transformerResponse` trả
 * nguyên `response` khi body không có field `data`, nên `{ responseType: 'blob',
 * observe: 'response' }` chạy được mà KHÔNG phải sửa file `[VENDORED]`.</p>
 */

/** RFC 5987: `filename*=UTF-8''ten%20file.pdf` (ưu tiên) hoặc `filename="ten file.pdf"`. */
const FILENAME_STAR = /filename\*=UTF-8''([^;]+)/i;
const FILENAME_PLAIN = /filename="?([^";]+)"?/i;

export const extractFileName = (contentDisposition: string | null, fallback: string): string => {
  if (!contentDisposition) {
    return fallback;
  }
  const starMatch = FILENAME_STAR.exec(contentDisposition);
  if (starMatch) {
    try {
      return decodeURIComponent(starMatch[1]);
    } catch {
      // Header hỏng thì đừng làm vỡ luồng tải — rơi xuống nhánh filename thường.
    }
  }
  const plainMatch = FILENAME_PLAIN.exec(contentDisposition);
  return plainMatch ? plainMatch[1] : fallback;
};

/** Lưu response blob thành file trên máy người dùng. */
export const saveBlobResponse = (response: HttpResponse<Blob>, fallbackName: string): void => {
  const blob = response.body;
  if (!blob) {
    return;
  }
  const fileName = extractFileName(response.headers.get('content-disposition'), fallbackName);
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  // Nhả object URL ngay sau khi trình duyệt nhận lệnh tải, tránh giữ blob trong RAM.
  URL.revokeObjectURL(url);
};

/** Mở blob trong tab mới (xem trước PDF online, không tải xuống). */
export const openBlobInNewTab = (response: HttpResponse<Blob>): string | null => {
  const blob = response.body;
  if (!blob) {
    return null;
  }
  // Bên gọi có trách nhiệm revoke khi đóng khung xem — trả URL về thay vì tự revoke.
  return URL.createObjectURL(blob);
};
