import { CommonModule } from '@angular/common';
import { Component, inject, OnDestroy } from '@angular/core';
import { SanitizeUrlPipe } from '@core/pipes/sanitize-url.pipe';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { FilePreviewDialogData } from '../dto/files-management.dto';

@Component({
  selector: 'dtnn-file-preview-dialog',
  standalone: true,
  imports: [CommonModule, CmmButtonComponent, CmmHeadingDirective, SanitizeUrlPipe, TranslatePipe],
  templateUrl: './file-preview-dialog.component.html',
  styleUrl: './file-preview-dialog.component.scss',
})
export class FilePreviewDialogComponent implements OnDestroy {
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly data = (inject(DynamicDialogConfig).data ?? {}) as FilePreviewDialogData;
  readonly url = URL.createObjectURL(this.data.blob);
  readonly isPdf = /\.pdf$/i.test(this.data.name);

  close(): void {
    this.dialogRef.close();
  }

  ngOnDestroy(): void {
    URL.revokeObjectURL(this.url);
  }
}
