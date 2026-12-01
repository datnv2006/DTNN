import { Injectable, inject } from '@angular/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';

/**
 * Đuôi tệp trình duyệt tự hiển thị được → MIME. Đuôi khác thì tải về đúng tên tệp.
 * Phải tự gán MIME: backend trả `application/octet-stream` cho mọi tệp (đo 2026-09-24), để nguyên
 * thì tab mới không hiển thị mà tải về với tên ngẫu nhiên.
 */
const PREVIEW_MIME: Record<string, string> = {
  pdf: 'application/pdf',
  png: 'image/png',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  gif: 'image/gif',
  bmp: 'image/bmp',
  webp: 'image/webp',
  txt: 'text/plain;charset=utf-8',
};

/** Giữ blob URL đủ lâu để tab mới nạp xong rồi mới thu hồi. */
const REVOKE_DELAY_MS = 60_000;

/**
 * Mở / tải tệp đính kèm của phân hệ chất lượng (`GET /inventory/api/documents/files/{fileId}/download`).
 *
 * VÌ SAO không dùng `<a [href]>` như trước: thẻ `<a>` do trình duyệt tự gọi nên KHÔNG đi qua
 * interceptor ⇒ không có header `Authorization`. Từ 2026-09-24 control-quality bật
 * `require-authentication` nên link trần trả 401. Gọi qua `AppHttpApiService` để có token.
 */
@Injectable({ providedIn: 'root' })
export class QualityFileDownloadService {
  private readonly http = inject(AppHttpApiService);

  /** Nội dung tệp (qua `AppHttpApiService` nên có token) — nguồn của popup "Xem tài liệu". */
  getBlob(fileId: number): Observable<Blob> {
    return this.http.get<Blob>(null, apiDtnn.qualityDocument.download, { fileId, responseType: 'blob' as 'json' });
  }

  open(fileId: number | null | undefined, fileName?: string | null, event?: Event): void {
    event?.preventDefault();
    if (fileId == null) {
      return;
    }
    const mime = PREVIEW_MIME[(fileName ?? '').split('.').pop()?.toLowerCase() ?? ''];
    // Mở tab NGAY trong sự kiện click: đợi xong request mới window.open là bị chặn popup.
    const tab = mime ? window.open('', '_blank') : null;
    if (tab) {
      tab.opener = null;
    }

    this.http
      .get<Blob>(null, apiDtnn.qualityDocument.download, { fileId, responseType: 'blob' as 'json' })
      .subscribe({
        next: (blob) => {
          const url = URL.createObjectURL(tab && mime ? new Blob([blob], { type: mime }) : blob);
          if (tab) {
            tab.location.href = url;
          } else {
            const link = document.createElement('a');
            link.href = url;
            link.download = fileName || `file-${fileId}`;
            link.click();
          }
          setTimeout(() => URL.revokeObjectURL(url), REVOKE_DELAY_MS);
        },
        error: () => tab?.close(),
      });
  }
}
