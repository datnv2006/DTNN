import { afterNextRender, ChangeDetectionStrategy, Component, ElementRef, inject, viewChild } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/** Dữ liệu truyền vào popup Thông báo. */
export interface NoticeDialogData {
  /** Khóa từ điển hoặc nguyên văn thông báo (pipe `translate` trả nguyên chuỗi nếu không phải khóa). */
  message: string;
}

/**
 * Popup "Thông báo" của màn xem báo cáo engine (bố cục như popup của màn Báo cáo chất lượng gạo nhập kho): biểu tượng
 * cảnh báo tròn ở giữa, tiêu đề và nội dung căn giữa, một nút Đóng. Dùng khi đơn vị cấp Kho bấm Lập báo cáo
 * (MD chung mục 3.4: nút vẫn enable, bấm thì báo "Kho không được phép lập báo cáo").
 *
 * Ghép từ phần dùng chung: `CommonDialogService` mở, `cmm-button`, `cmmHeading`, `cmmText`, PrimeIcons, màu theo theme.
 */
@Component({
  selector: 'dtnn-report-viewer-notice-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective, CmmTextDirective],
  templateUrl: './notice-dialog.component.html',
  styleUrl: './notice-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NoticeDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly closeButton = viewChild('closeButton', { read: ElementRef });

  /** Nội dung cần báo. */
  readonly message = (inject(DynamicDialogConfig).data as NoticeDialogData | undefined)?.message ?? '';

  constructor() {
    // Mở popup thì đưa focus vào nút Đóng để Enter / Space đóng được ngay bằng bàn phím.
    afterNextRender(() => {
      const button = (this.closeButton()?.nativeElement as HTMLElement | undefined)?.querySelector('button');
      (button ?? this.host.nativeElement).focus();
    });
  }

  /** Nút Đóng / ✕: đóng popup. */
  handleClose(): void {
    this.dialogRef.close();
  }
}
