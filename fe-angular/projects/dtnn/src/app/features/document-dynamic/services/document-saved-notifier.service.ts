import { Injectable } from '@angular/core';
import { Observable, Subject } from 'rxjs';

const CHANNEL_NAME = 'dtnn-document-saved';

/**
 * Thông báo "chứng từ vừa lưu / xóa / đổi trạng thái" để danh sách đang mở của đúng loại chứng từ đó tự tải lại
 * (QLCL md: biên bản lập ở cây ↔ tab của menu cùng một nguồn DOC_HEADER, danh sách đang mở tự cập nhật). Phát trong cùng tab
 * (Subject) lẫn sang tab khác của cùng trình duyệt (BroadcastChannel); không có BroadcastChannel thì chỉ còn trong tab.
 */
@Injectable({ providedIn: 'root' })
export class DocumentSavedNotifier {
  private readonly subject = new Subject<string | null>();
  private readonly channel: BroadcastChannel | null = null;

  /** Mã loại chứng từ (DOC_TYPE.CODE) vừa thay đổi; `null` = không biết loại (vd xóa) ⇒ mọi danh sách nạp lại. */
  readonly saved$: Observable<string | null> = this.subject.asObservable();

  constructor() {
    try {
      if (typeof BroadcastChannel !== 'undefined') {
        this.channel = new BroadcastChannel(CHANNEL_NAME);
        this.channel.onmessage = (event: MessageEvent<{ code?: unknown }>) => {
          const code = event.data?.code;
          this.subject.next(typeof code === 'string' && code ? code : null);
        };
      }
    } catch {
      this.channel = null;
    }
  }

  notify(docTypeCode?: string | null): void {
    const code = toCode(docTypeCode);
    // BroadcastChannel không gửi lại cho chính context phát ⇒ phát cục bộ riêng
    this.subject.next(code);
    try {
      this.channel?.postMessage({ code });
    } catch {
      // bỏ qua: tab khác nạp lại danh sách khi người dùng bấm Tìm kiếm / đổi tab
    }
  }
}

/** Mã loại chứng từ đã lưu; rỗng/undefined ⇒ null (= mọi danh sách nạp lại). */
function toCode(docTypeCode?: string | null): string | null {
  return docTypeCode || null;
}
