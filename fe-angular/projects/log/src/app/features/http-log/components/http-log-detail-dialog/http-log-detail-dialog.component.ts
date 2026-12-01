import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { HTTP_LOG_ORIGIN_META } from '../../constants/http-log.const';
import type { HttpLogDetail } from '../../dto/http-log.dto';

/** 4 khối nội dung của lượt gọi, hiện theo tab để dialog không dài vô tận. */
type DetailTab = 'requestHeaders' | 'requestBody' | 'responseHeaders' | 'responseBody';

/**
 * Popup chi tiết một lượt gọi HTTP: headers + body **cả 2 chiều** của cùng lượt gọi
 * (Mongo `http_exchange_log`, `id` = `correlationId` của Logbook).
 *
 * Mở qua `CommonDialogService.openDialog(...)` nên nhận dữ liệu bằng `DynamicDialogConfig.data`.
 *
 * ⚠️ Nội dung ở đây chứa header `Authorization` và body nghiệp vụ. Màn hình CỐ Ý render bằng
 * chữ thuần (`{{ }}` trong `<pre>`), KHÔNG `innerHTML`: body là dữ liệu ngoài, bơm vào DOM là
 * mở đường XSS ngay trong màn quản trị.
 */
@Component({
  selector: 'log-http-log-detail-dialog',
  standalone: true,
  imports: [CommonModule, TranslateModule, CmmTextDirective, CmmHeadingDirective, CmmButtonComponent],
  templateUrl: './http-log-detail-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HttpLogDetailDialogComponent {
  private readonly config = inject(DynamicDialogConfig);
  private readonly ref = inject(DynamicDialogRef);

  /**
   * `| undefined` là SỰ THẬT chứ không phải phòng xa: `config.data?.detail` có thể không có.
   * Khai non-null rồi dùng `detail?.` trong template thì Angular báo NG8107 "bỏ `?.` đi được" —
   * làm theo là template nổ runtime đúng lúc dữ liệu thiếu.
   */
  readonly detail: HttpLogDetail | undefined = this.config.data?.detail;

  readonly activeTab = signal<DetailTab>('requestBody');

  readonly tabs: { key: DetailTab; labelKey: string }[] = [
    { key: 'requestHeaders', labelKey: 'httpLog.detail.requestHeaders' },
    { key: 'requestBody', labelKey: 'httpLog.detail.requestBody' },
    { key: 'responseHeaders', labelKey: 'httpLog.detail.responseHeaders' },
    { key: 'responseBody', labelKey: 'httpLog.detail.responseBody' },
  ];

  setTab(tab: DetailTab): void {
    this.activeTab.set(tab);
  }

  /**
   * Nội dung tab đang chọn. JSON được định dạng lại cho dễ đọc; không phải JSON thì giữ nguyên.
   *
   * Logbook lưu body dưới dạng CHUỖI (có thể đã bị cắt bớt nếu vượt ngưỡng cấu hình), nên
   * `JSON.parse` hỏng là chuyện bình thường — không phải lỗi.
   */
  tabContent(): string {
    const raw = this.detail?.[this.activeTab()];
    if (!raw) {
      return '';
    }
    try {
      return JSON.stringify(JSON.parse(raw), null, 2);
    } catch {
      return raw;
    }
  }

  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  /** null/rỗng hiện dấu gạch để phân biệt với chuỗi rỗng thật. */
  display(value: string | number | boolean | null | undefined): string {
    return value === null || value === undefined || value === '' ? '—' : String(value);
  }

  /**
   * Nhãn chiều gọi — CÙNG nguồn `HTTP_LOG_ORIGIN_META` với cột Chiều gọi của lưới ("Gọi vào" /
   * "Gọi ra"), không hiện mã thô `SERVER`/`CLIENT`. Trả khoá i18n; mã lạ thì trả nguyên mã.
   */
  originLabel(origin: string | null | undefined): string {
    if (!origin) {
      return '—';
    }
    return HTTP_LOG_ORIGIN_META[origin]?.label ?? origin;
  }

  /** URL đầy đủ dựng lại từ 5 field rời — người đọc log cần thấy nguyên đường gọi. */
  fullUrl(): string {
    const d = this.detail;
    if (!d) {
      return '';
    }
    const port = d.port === null || d.port === undefined ? '' : `:${d.port}`;
    const query = d.query ? `?${d.query}` : '';
    return `${d.scheme ?? ''}://${d.host ?? ''}${port}${d.path ?? ''}${query}`;
  }

  close(): void {
    this.ref.close();
  }
}
