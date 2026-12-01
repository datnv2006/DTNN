import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  type ElementRef,
  inject,
  signal,
  ViewChild,
} from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { STOCK_CARD_LABEL } from '../../constants/stock-card.const';
import { estimatePrintPages, formatPageCount } from '../../../shared/utils/print-pages.util';
import type { StockCardPrintData } from '../../dto/stock-card.dto';
import { formatDateTimeMinute, formatQty } from '../../utils/stock-card.util';

/**
 * Popup **Xem văn bản — Thẻ kiểm kê** (prototype `#modalXemVanBan`), mẫu tương tự Thẻ kho S21-H.
 *
 * Dựng bản in bằng HTML ngay trên FE như prototype, KHÔNG qua `/doc-preview` (docx → PDF): mẫu
 * `.docx` Thẻ kiểm kê chưa có trên MinIO. Dữ liệu truyền vào qua `data` — bản ghi đã lưu hoặc form
 * đang nhập — nên xem được cả khi chưa bấm Lưu.
 *
 * Mã QHNS, tên người ký, số trang: chưa có nguồn dữ liệu (prototype gán cứng) nên để dòng chấm.
 */
@Component({
  selector: 'dtnn-stock-card-print-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './stock-card-print-dialog.component.html',
  styleUrl: './stock-card-print-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardPrintDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as StockCardPrintData;

  @ViewChild('sheet') sheet?: ElementRef<HTMLElement>;

  readonly label = STOCK_CARD_LABEL;

  /** "Thẻ này có NN trang" — mặc định theo số trang của bản in hiện tại (đo sau khi tờ dựng xong). */
  readonly pageCount = signal('01');

  constructor() {
    afterNextRender(() => {
      if (this.sheet) {
        this.pageCount.set(formatPageCount(estimatePrintPages(this.sheet.nativeElement)));
      }
    });
  }

  get lines() {
    return this.data.lines ?? [];
  }

  /** Cộng Số lượng tồn (thực tế kiểm kê) */
  get total(): string {
    return formatQty(this.lines.reduce((sum, line) => sum + (Number(line.actualQty) || 0), 0));
  }

  /** Cộng Số lượng tồn (hệ thống tính) */
  get totalBook(): string {
    return formatQty(this.lines.reduce((sum, line) => sum + (Number(line.bookQty) || 0), 0));
  }

  get cutoffTime(): string {
    return formatDateTimeMinute(this.data.cutoffTime);
  }

  get cardDate(): string {
    return formatDate(this.data.cardDate, false);
  }

  get year(): string {
    return String(new Date().getFullYear());
  }

  qty(value?: number | null): string {
    return formatQty(value);
  }

  handleClose(): void {
    this.dialogRef.close();
  }

  /** In đúng phần bản in, không in cả khung app. */
  handlePrint(): void {
    const html = this.sheet?.nativeElement.outerHTML;
    const win = html ? window.open('', '_blank', 'width=900,height=700') : null;
    if (!win) {
      return;
    }
    win.document.documentElement.innerHTML = `<head><meta charset="utf-8"><title>${this.label.title}</title>
      <style>${PRINT_CSS}</style></head><body>${html}</body>`;
    win.focus();
    win.print();
  }
}

/** CSS của cửa sổ in — trùng các quy tắc `.stock-card-sheet` trong file scss của component. */
const PRINT_CSS = `
  body { margin: 24px; }
  .stock-card-sheet { font-family: 'Times New Roman', serif; font-size: 13px; color: #000; }
  .stock-card-sheet__top { display: flex; justify-content: space-between; }
  .stock-card-sheet__title { text-align: center; font-size: 20px; font-weight: 700; text-transform: uppercase; margin: 16px 0 4px; }
  .stock-card-sheet__sub { text-align: center; font-style: italic; margin: 0; }
  .stock-card-sheet__meta { display: flex; justify-content: space-between; margin: 12px 0; }
  .stock-card-sheet table { width: 100%; border-collapse: collapse; }
  .stock-card-sheet th, .stock-card-sheet td { border: 1px solid #000; padding: 4px 6px; }
  .stock-card-sheet th { text-align: center; }
  .text-center { text-align: center; } .text-right { text-align: right; }
  .stock-card-sheet__notes { margin-top: 12px; }
  .stock-card-sheet__notes p { margin: 2px 0; }
  .stock-card-sheet__signs { display: grid; grid-template-columns: repeat(3, 1fr); text-align: center; margin-top: 16px; }
  .stock-card-sheet__signs strong { display: block; }
  .stock-card-sheet__signs em { display: block; margin-bottom: 64px; }
`;
