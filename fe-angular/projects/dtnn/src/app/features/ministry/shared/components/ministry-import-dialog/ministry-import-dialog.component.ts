import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CdtnnFileUploadComponent, CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { MINISTRY_IMPORT_MAX_BYTES } from '../../ministry.const';
import type { MinistryFacadeBase } from '../../ministry.facade';

export interface MinistryImportDialogData {
  facade: MinistryFacadeBase;
}

/**
 * Popup "Nhập từ file": tải file mẫu + chọn file `.xlsx` + Nhập. Kết quả (toast, tự tải file
 * "kết quả nhập" khi có dòng lỗi, nạp lại danh sách) do facade lo; popup chỉ đóng khi nhập xong.
 */
@Component({
  selector: 'cdtnn-ministry-import-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmButtonComponent, CmmHeadingDirective, CdtnnFileUploadComponent],
  templateUrl: './ministry-import-dialog.component.html',
  styleUrl: './ministry-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  readonly facade = (inject(DynamicDialogConfig).data as MinistryImportDialogData).facade;

  readonly maxSizeMb = MINISTRY_IMPORT_MAX_BYTES / (1024 * 1024);
  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);

  onFilesChange(files: File[]): void {
    this.files.set(files);
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (file && !this.facade.importing()) {
      this.facade.importFile(file, () => this.dialogRef.close(true));
    }
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
