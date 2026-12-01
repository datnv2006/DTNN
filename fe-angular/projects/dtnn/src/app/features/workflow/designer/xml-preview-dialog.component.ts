import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig } from 'primeng/dynamicdialog';
import { CmmButtonComponent, CmmHeadingDirective, ToastService } from '@cdtnn-core/ui';
import { downloadBpmn } from './bpmn/bpmn-io';

interface XmlPreviewDialogData {
  /** Nội dung BPMN XML đã format. */
  xml: string;
  /** Tên file khi tải về (không kèm đuôi). */
  fileName: string;
}

/** Dialog xem BPMN XML (chỉ đọc) + chép clipboard + tải file .bpmn. */
@Component({
  selector: 'cdtnn-xml-preview-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './xml-preview-dialog.component.html',
  styleUrl: './xml-preview-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class XmlPreviewDialogComponent {
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly translate = inject(TranslateService);
  private readonly toast = inject(ToastService);

  private readonly data = this.dialogConfig.data as XmlPreviewDialogData | undefined;

  readonly xml = this.data?.xml ?? '';
  readonly fileName = this.data?.fileName ?? 'process';
  readonly copied = signal(false);

  async handleCopy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.xml);
      this.copied.set(true);
      this.toast.success(this.translate.instant('workflow.xml.copiedToast'));
      setTimeout(() => this.copied.set(false), 1500);
    } catch {
      // Clipboard API bị chặn khi trang không chạy trên secure context (http + host khác localhost)
      // hoặc người dùng từ chối quyền. Nói rõ cách thay thế thay vì chỉ báo "thất bại".
      this.toast.error(this.translate.instant('workflow.xml.copyFailedDesc'));
    }
  }

  handleDownload(): void {
    downloadBpmn(this.xml, this.fileName);
  }
}
