import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  type ElementRef,
  inject,
  type OnDestroy,
  signal,
  ViewChild,
} from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { formatQty } from '../../../stock-card/utils/stock-card.util';
import { BIN_CARD_LABEL } from '../../constants/bin-card.const';
import { VOUCHER_DIRECTION } from '../../../shared/constants/storage.const';
import { estimatePrintPages, formatPageCount } from '../../../shared/utils/print-pages.util';
import type { BinCardLine, BinCardPrintData } from '../../dto/bin-card.dto';

/** Một dòng biến động trên bảng S21-H. */
interface MovementRow {
  line: BinCardLine;
  /** Tồn trước phiếu = Tồn ∓ Số lượng */
  opening: number;
}

/**
 * Popup **Xem văn bản — Thẻ kho (Mẫu S21-H)** (prototype `#modalPreview`).
 *
 * Dựng bản in bằng HTML ngay trên FE như prototype, KHÔNG qua `/doc-preview` (docx → PDF): mẫu `.docx`
 * S21-H chưa có trên MinIO. Dữ liệu truyền vào qua `data` — bản ghi đã lưu hoặc form đang nhập — nên xem
 * được cả khi chưa bấm Lưu.
 *
 * Bảng biến động: Tồn đầu kỳ → phát sinh theo phiếu (mỗi dòng hàng của MẶT HÀNG ĐẦU một dòng) → Cộng phát sinh →
 * Kiểm kê cuối kỳ. Mã QHNS, tên người ký, số tờ: chưa có nguồn dữ liệu (prototype gán cứng) nên để dòng chấm.
 */
@Component({
  selector: 'dtnn-bin-card-print-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './bin-card-print-dialog.component.html',
  styleUrl: './bin-card-print-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BinCardPrintDialogComponent implements OnDestroy {
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as BinCardPrintData;

  @ViewChild('sheet') sheet?: ElementRef<HTMLElement>;
  pdfFrame?: ElementRef<HTMLIFrameElement>;

  /** PDF do backend sinh/lưu — có thì hiện thay cho bản dựng HTML. */
  private readonly pdfObjectUrl = this.data.pdfBlob ? URL.createObjectURL(this.data.pdfBlob) : null;
  readonly hasPdf = this.pdfObjectUrl !== null;

  /** Gán `src` trực tiếp cho iframe (blob URL tự tạo) — không qua binding nên không cần bypass sanitizer. */
  @ViewChild('pdfFrame') set pdfFrameRef(ref: ElementRef<HTMLIFrameElement> | undefined) {
    this.pdfFrame = ref;
    if (ref && this.pdfObjectUrl) {
      ref.nativeElement.src = this.pdfObjectUrl;
    }
  }

  readonly label = BIN_CARD_LABEL;

  /** "Thẻ này có NN trang" — mặc định theo số trang của bản in hiện tại (chỉ bản dựng HTML; bản PDF do backend sinh). */
  readonly pageCount = signal('01');

  constructor() {
    afterNextRender(() => {
      if (this.sheet) {
        this.pageCount.set(formatPageCount(estimatePrintPages(this.sheet.nativeElement)));
      }
    });
  }

  readonly isImport = this.data.voucherDirection !== VOUCHER_DIRECTION.EXPORT;

  /**
   * Mẫu S21-H chỉ có MỘT dòng "Tên vật liệu" nên in mặt hàng ĐẦU của thẻ (prototype lấy `hangHoa[0]`); mặt hàng đó
   * nhiều đơn giá thì giữ đủ các dòng của nó. Mặt hàng khác trên thẻ không in. Phải trùng `printedLines` của
   * `BinCardServiceImpl` (bản PDF lưu lúc Gửi duyệt).
   */
  private readonly printedLines: BinCardLine[] = (() => {
    const lines = this.data.lines ?? [];
    const firstGoodsId = lines[0]?.goodsId ?? null;
    return lines.filter((line) => (line.goodsId ?? null) === firstGoodsId);
  })();

  readonly rows: MovementRow[] = this.printedLines.map((line) => {
    const qty = Number(line.qty) || 0;
    const stock = Number(line.stockQty) || 0;
    return { line, opening: this.isImport ? stock - qty : stock + qty };
  });

  get goodsNames(): string {
    return [...new Set(this.rows.map((row) => row.line.goodsName).filter(Boolean))].join('; ');
  }

  get goodsCodes(): string {
    return [...new Set(this.rows.map((row) => row.line.goodsCode).filter(Boolean))].join('; ');
  }

  get uoms(): string {
    return [...new Set(this.rows.map((row) => row.line.uom).filter(Boolean))].join('; ');
  }

  get openingTotal(): string {
    return formatQty(this.rows.reduce((sum, row) => sum + row.opening, 0));
  }

  get qtyTotal(): string {
    return formatQty(this.rows.reduce((sum, row) => sum + (Number(row.line.qty) || 0), 0));
  }

  get stockTotal(): string {
    return formatQty(this.rows.reduce((sum, row) => sum + (Number(row.line.stockQty) || 0), 0));
  }

  get movementText(): string {
    return `${this.isImport ? 'Nhập kho' : 'Xuất kho'} theo phiếu ${this.data.voucherNo ?? ''}`.trim();
  }

  get year(): string {
    return String(new Date().getFullYear());
  }

  date(value?: string | null): string {
    return formatDate(value, false);
  }

  qty(value?: number | null): string {
    return formatQty(value);
  }

  handleClose(): void {
    this.dialogRef.close();
  }

  ngOnDestroy(): void {
    if (this.pdfObjectUrl) {
      URL.revokeObjectURL(this.pdfObjectUrl);
    }
  }

  /** In đúng phần bản in, không in cả khung app. */
  handlePrint(): void {
    if (this.hasPdf) {
      this.pdfFrame?.nativeElement.contentWindow?.print();
      return;
    }
    const html = this.sheet?.nativeElement.outerHTML;
    const win = html ? window.open('', '_blank', 'width=1000,height=700') : null;
    if (!win) {
      return;
    }
    win.document.documentElement.innerHTML = `<head><meta charset="utf-8"><title>${this.label.title}</title>
      <style>${PRINT_CSS}</style></head><body>${html}</body>`;
    win.focus();
    win.print();
  }
}

/** CSS của cửa sổ in — trùng các quy tắc `.bin-card-sheet` trong file scss của component. */
const PRINT_CSS = `
  body { margin: 24px; }
  .bin-card-sheet { font-family: 'Times New Roman', serif; font-size: 13px; color: #000; }
  .bin-card-sheet__top { display: flex; justify-content: space-between; }
  .bin-card-sheet__form { text-align: right; }
  .bin-card-sheet__title { text-align: center; font-size: 20px; font-weight: 700; text-transform: uppercase; margin: 16px 0 4px; }
  .bin-card-sheet__sub { text-align: center; font-style: italic; margin: 0; }
  .bin-card-sheet__meta { display: flex; justify-content: space-between; margin: 12px 0; }
  .bin-card-sheet__line { margin: 2px 0; }
  .bin-card-sheet__line--split { display: flex; justify-content: space-between; gap: 16px; }
  .bin-card-sheet table { width: 100%; border-collapse: collapse; margin-top: 6px; }
  .bin-card-sheet th, .bin-card-sheet td { border: 1px solid #000; padding: 4px 6px; }
  .bin-card-sheet th { text-align: center; }
  .text-center { text-align: center; } .text-right { text-align: right; }
  .bin-card-sheet__notes { margin-top: 12px; }
  .bin-card-sheet__notes p { margin: 2px 0; }
  .bin-card-sheet__signs { display: grid; grid-template-columns: repeat(3, 1fr); text-align: center; margin-top: 16px; }
  .bin-card-sheet__signs strong { display: block; }
  .bin-card-sheet__signs em { display: block; margin-bottom: 64px; }
`;
