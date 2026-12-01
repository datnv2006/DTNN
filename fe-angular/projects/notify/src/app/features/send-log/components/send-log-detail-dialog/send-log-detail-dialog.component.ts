import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { NOTIFY_SEND_STATUS } from '@core/api.notify.const';
import {
  SEND_LOG_CHANNEL_META,
  SEND_LOG_RETRY_CHANNELS,
  SEND_LOG_STATUS_META,
} from '../../constants/send-log.const';
import type { NotifySendLog, SendLogDetailDialogData } from '../../dto/send-log.dto';

/** 3 khối nội dung, hiện theo tab để dialog không dài vô tận. */
type DetailTab = 'body' | 'variables' | 'provider';

/**
 * Popup chi tiết một lượt gửi thông báo (Mongo `notify_send_log`).
 *
 * Mở qua `CommonDialogService.openDialog(...)` nên nhận dữ liệu bằng `DynamicDialogConfig.data`.
 *
 * <h2>Thứ quan trọng nhất của màn này</h2>
 * Với 5 trạng thái KHÔNG-GỬI, `errorMessage` là **lý do đọc được** — nó hiện NGAY ở đầu dialog,
 * không nằm trong tab, vì đó là thứ người vận hành mở dialog để xem. Riêng `RENDER_ERROR` thì
 * `errorMessage` là nguyên văn lỗi FreeMarker, đủ để người soạn template sửa mà không phải mở
 * log service.
 *
 * <h2>Render bằng chữ thuần</h2>
 * ⚠️ `renderedBody` có thể là HTML (`contentType='HTML'`) và nó đến từ dữ liệu ngoài. Màn hình
 * CỐ Ý hiện bằng chữ thuần (`{{ }}` trong `<pre>`), KHÔNG `innerHTML` — bơm vào DOM là mở đường
 * XSS ngay trong màn quản trị. Backend đã escape giá trị nội suy khi render, nhưng phần markup
 * của chính template thì không (và không nên) bị escape, nên chuỗi này vẫn là HTML sống.
 */
@Component({
  selector: 'ntf-send-log-detail-dialog',
  standalone: true,
  imports: [CommonModule, TranslateModule, CmmTextDirective, CmmHeadingDirective, CmmButtonComponent, StatusBadgeDirective, CmmTabsComponent, CmmTabListComponent, CmmTabComponent],
  templateUrl: './send-log-detail-dialog.component.html',
  styleUrl: './send-log-detail-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SendLogDetailDialogComponent {
  private readonly config = inject(DynamicDialogConfig);
  private readonly ref = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);

  /**
   * `| undefined` là SỰ THẬT chứ không phải phòng xa: `config.data?.detail` có thể không có.
   * Khai non-null rồi dùng `detail?.` trong template thì Angular báo NG8107 "bỏ `?.` đi được" —
   * làm theo là template nổ runtime đúng lúc dữ liệu thiếu.
   */
  private readonly data: SendLogDetailDialogData | undefined = this.config.data;

  /** Signal để cập nhật tại chỗ sau khi bấm Gửi lại (backend trả dòng log mới). */
  private readonly row = signal<NotifySendLog | undefined>(this.data?.detail);

  get detail(): NotifySendLog | undefined {
    return this.row();
  }

  readonly resending = signal(false);

  readonly activeTab = signal<DetailTab>('body');

  readonly tabs: { key: DetailTab; labelKey: string }[] = [
    { key: 'body', labelKey: 'sendLog.detail.body' },
    { key: 'variables', labelKey: 'sendLog.detail.variables' },
    { key: 'provider', labelKey: 'sendLog.detail.provider' },
  ];

  /** `cmm-tabs` phát `string | number | undefined` — chỉ nhận đúng khoá tab đã khai. */
  setTab(tab: string | number | undefined): void {
    const found = this.tabs.find((t) => t.key === tab);
    if (found) {
      this.activeTab.set(found.key);
    }
  }

  /** `true` khi lượt gửi KHÔNG tới được người nhận — quyết định có hiện khối lý do ở đầu dialog. */
  isFailure(): boolean {
    const s = this.detail?.status;
    return !!s && s !== NOTIFY_SEND_STATUS.SENT;
  }

  /**
   * Nội dung tab đang chọn.
   *
   * `variables` là object nên `JSON.stringify` cho dễ đọc. `providerResponse` là CHUỖI thô của
   * gateway — thử định dạng lại nếu là JSON, không phải JSON thì giữ nguyên (rất nhiều gateway
   * SMS trả text thuần hoặc XML, `JSON.parse` hỏng là chuyện bình thường, không phải lỗi).
   */
  tabContent(): string {
    switch (this.activeTab()) {
      case 'body':
        return this.detail?.renderedBody ?? '';
      case 'variables':
        return this.detail?.variables ? JSON.stringify(this.detail.variables, null, 2) : '';
      case 'provider':
        return prettyJsonOrRaw(this.detail?.providerResponse);
      default:
        return '';
    }
  }

  statusMeta(): { label: string; status: StatusType } {
    const meta = SEND_LOG_STATUS_META[this.detail?.status ?? ''];
    return meta ?? { label: this.detail?.status ?? '—', status: 'disabled' };
  }

  channelMeta(): { label: string; status: StatusType } {
    const meta = SEND_LOG_CHANNEL_META[this.detail?.channelCode ?? ''];
    return meta ?? { label: this.detail?.channelCode ?? '—', status: 'disabled' };
  }

  /** Khoá i18n thì dịch, mã thô thì trả nguyên — nhãn badge có thể là 1 trong 2. */
  badgeText(meta: { label: string }): string {
    return meta.label.includes('.') ? this.translate.instant(meta.label) : meta.label;
  }

  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  /** `null` = KHÔNG BIẾT (SMS retry ở tầng tích hợp, không trả số lần về) — không hiện "1" giả. */
  displayAttempt(): string {
    const n = this.detail?.attemptCount;
    return n === null || n === undefined ? this.translate.instant('sendLog.detail.attemptUnknown') : String(n);
  }

  /** "x / y" lượt; dòng cũ chưa có `maxAttempts` thì chỉ hiện số đã gửi. */
  displayAttemptOfMax(): string {
    const max = this.detail?.maxAttempts;
    return max ? `${this.displayAttempt()} / ${max}` : this.displayAttempt();
  }

  isRetrying(): boolean {
    return this.detail?.status === NOTIFY_SEND_STATUS.RETRYING;
  }

  /** Nút Gửi lại: chỉ lượt FAILED của EMAIL/SMS/MOBILE có nội dung đã render (khớp luật backend). */
  canResend(): boolean {
    const d = this.detail;
    return !!this.data?.resend && !!d && d.status === NOTIFY_SEND_STATUS.FAILED && !!d.renderedBody
      && SEND_LOG_RETRY_CHANNELS.includes(d.channelCode ?? '');
  }

  resend(): void {
    const id = this.detail?.id;
    if (!id || !this.data?.resend || this.resending()) {
      return;
    }
    this.resending.set(true);
    this.data.resend(id).subscribe({
      next: (updated: NotifySendLog): void => {
        this.row.set(updated);
        this.resending.set(false);
      },
      error: (): void => this.resending.set(false),
    });
  }

  attemptBy(by?: string | null): string {
    return by || this.translate.instant('sendLog.detail.auto');
  }

  close(): void {
    this.ref.close();
  }
}

function prettyJsonOrRaw(raw?: string | null): string {
  if (!raw) {
    return '';
  }
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}
