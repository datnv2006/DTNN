import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { formatLogDateTime } from '../../constants/preservation-log.util';
import { formatNumber } from '@utils/format-number';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import {
  PRESERVATION_BOOK_LOGO_SRC,
  PRESERVATION_BOOK_SIGN_ROLES,
  preservationBookOrgHeader,
} from '../../constants/preservation-book.const';
import type { PreservationBookPrintDialogData, PreservationLog } from '../../dto/preservation-book.dto';

/**
 * Popup **Xem trước bản in Sổ theo dõi bảo quản (Mẫu M05-HD)**.
 *
 * Nội dung theo đặc tả 01/10 mục "Xem trước & Phê duyệt": trang bìa 1 trang có khung viền — header
 * "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC …" (gạch chân) + logo Dự trữ Nhà nước + tiêu đề 2 dòng + "Số: …"
 * (gạch chân), khối thông tin bìa, **bảng ký 4 vai trò**; sang trang mới là bảng nhật ký có cột
 * "Ký và ghi tên".
 *
 * <p>Nút In in ĐÚNG khối bản in nhờ cặp class `doc-print-area` / `doc-print-hide` khai ở
 * `styles.scss` — không mở tab mới (trình duyệt hay chặn popup) và không nhân bản DOM.</p>
 *
 * <p>Cột "Ký và ghi tên" của bảng nhật ký hiện tên người ký (`signerName`, từ `DOC_SIGNATURE`) ở dòng
 * đã ký số; dòng chưa ký để trống cho ký tay.</p>
 *
 * <p><b>Bảng chữ ký 4 ô trên trang bìa</b> (So-bao-quan.md 28/10): chân nào đã ký số thì ô hiện họ tên + "✓ Đã ký số"; bị
 * Từ chối thì "✕ Từ chối"; chưa ký để trống. Dữ liệu theo `book.signSlots` do backend dựng từ `DOC_SIGNATURE`; sổ Đã duyệt từ
 * trước (chưa ghi nhận từng chân) backend trả đủ 4 ô đã ký.</p>
 *
 * <p>⚠ Hiện chưa có màn nào mở popup này: "Xem văn bản" của sổ đi qua PDF dựng ở backend
 * (`DocumentPrintPreviewDialogComponent`). Bảng chữ ký ở đây sẵn sàng khi popup được nối lại.</p>
 */
@Component({
  selector: 'dtnn-preservation-book-print-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmHeadingDirective, CmmButtonComponent],
  templateUrl: './preservation-book-print-dialog.component.html',
  styleUrl: './preservation-book-print-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationBookPrintDialogComponent {
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  private readonly data = this.dialogConfig.data as PreservationBookPrintDialogData | undefined;

  readonly book = this.data?.book;
  readonly logs: PreservationLog[] = this.data?.logs ?? [];
  readonly signRoles = PRESERVATION_BOOK_SIGN_ROLES;
  /** 4 ô chữ ký theo thứ tự bản in — `signRoles[i]` đi với `signSlots[i]`. Backend luôn trả đủ 4; thiếu thì ô trống. */
  readonly signCells = computed(() =>
    this.signRoles.map((role, index) => ({ role, slot: this.book?.signSlots?.[index] ?? null })),
  );
  readonly logoSrc = PRESERVATION_BOOK_LOGO_SRC;
  readonly orgHeader = preservationBookOrgHeader(this.book?.branchName);

  /** Chỉ Chờ duyệt mới hiện Phê duyệt/Từ chối; mở từ panel nhật ký thì luôn ẩn (chỉ xem/in). */
  readonly canApprove = computed(() => !this.data?.readOnly && this.book?.approvalStatus === 'ChoDuyet');

  /** "Lô …/Ngăn …/Kho …" — đúng cách bản in M05-HD ghép vị trí kho. */
  readonly locationLabel = computed(() => {
    // Ghép lại từ các field đã tách: "Lô … / Ngăn … / Kho …" (đặc tả 30/09).
    const parts = [this.book?.lotName, this.book?.compartmentName, this.book?.buildingName].filter(Boolean);
    return parts.length ? parts.join(' / ') : this.book?.binName || '—';
  });

  readonly qtyLabel = computed(() => {
    if (this.book?.qty == null) {
      return '—';
    }
    const qty = formatNumber(this.book.qty);
    return this.book.uom ? `${qty} ${this.book.uom}` : qty;
  });

  readonly importPeriodLabel = computed(() => {
    const from = formatDate(this.book?.importFromDate, false);
    const to = formatDate(this.book?.importToDate, false);
    if (!from && !to) {
      return '—';
    }
    if (!from) {
      return `đến ${to}`;
    }
    if (!to) {
      return `từ ${from}`;
    }
    return `từ ${from} đến ${to}`;
  });

  text(value?: string | null): string {
    return (value ?? '').trim() || '—';
  }

  /** Ngày kiểm tra của một lần ghi — có cả giờ. */
  dateTime(value?: string | null): string {
    return formatLogDateTime(value) || '—';
  }

  date(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  /**
   * In khối bản in.
   *
   * `window.print()` chặn luồng cho tới khi hộp thoại in đóng nên bỏ class ngay sau đó là an toàn;
   * `try/finally` để hộp thoại bị hủy vẫn không bỏ sót việc dọn class trên `<body>`.
   */
  handlePrint(): void {
    const body = document.body;
    body.classList.add('is-printing-doc');
    try {
      window.print();
    } finally {
      body.classList.remove('is-printing-doc');
    }
  }

  handleApprove(): void {
    this.dialogRef.close('approve');
  }

  handleReject(): void {
    this.dialogRef.close('reject');
  }

  handleClose(): void {
    this.dialogRef.close(null);
  }
}
