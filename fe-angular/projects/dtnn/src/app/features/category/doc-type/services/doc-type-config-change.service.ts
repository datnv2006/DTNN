import { Injectable } from '@angular/core';
import { Observable, Subject } from 'rxjs';

const CHANNEL_NAME = 'dtnn-doc-type-config-change';

/**
 * Thông báo "cấu hình chứng từ vừa được lưu" để các màn đang hiển thị form của chứng từ đó
 * (workspace nhập liệu…) tự tải lại. Phát cả trong cùng tab (Subject) lẫn sang tab khác của cùng
 * trình duyệt (BroadcastChannel). Không có BroadcastChannel thì chỉ còn thông báo trong tab.
 */
@Injectable({ providedIn: 'root' })
export class DocTypeConfigChangeService {
  private readonly subject = new Subject<string>();
  private readonly channel: BroadcastChannel | null = null;

  /** Mã chứng từ (DOC_TYPE.CODE) vừa đổi cấu hình. */
  readonly changes$: Observable<string> = this.subject.asObservable();

  constructor() {
    try {
      if (typeof BroadcastChannel !== 'undefined') {
        this.channel = new BroadcastChannel(CHANNEL_NAME);
        this.channel.onmessage = (event: MessageEvent<{ code?: unknown }>) => {
          const code = event.data?.code;
          if (typeof code === 'string' && code) {
            this.subject.next(code);
          }
        };
      }
    } catch {
      this.channel = null;
    }
  }

  notify(code?: string | null): void {
    if (!code) {
      return;
    }
    // BroadcastChannel không gửi lại cho chính context phát ⇒ phát cục bộ riêng
    this.subject.next(code);
    try {
      this.channel?.postMessage({ code });
    } catch {
      // bỏ qua: tab khác sẽ nạp lại cấu hình khi người dùng mở/chọn lại biểu mẫu
    }
  }
}
