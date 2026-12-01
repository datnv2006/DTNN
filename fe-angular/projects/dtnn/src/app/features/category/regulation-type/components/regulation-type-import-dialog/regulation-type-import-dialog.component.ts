import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmProgressBarComponent,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { RegulationTypeService } from '../../services/regulation-type.service';

interface ImportResult {
  success: number;
  failed: number;
  fileContent?: string;
  fileName?: string;
  errors?: { row: number; message: string }[];
}

/**
 * Dialog import danh sách loại văn bản từ file Excel/CSV.
 *
 * Hỗ trợ:
 * - Chọn / kéo-thả file và kiểm định dạng (.xlsx, .xls, .csv), dung lượng qua cdtnn-file-upload
 * - Hiển thị progress bar khi upload bằng cmm-progressbar
 * - Hiển thị kết quả import (thành công / thất bại)
 */
@Component({
  selector: 'cdtnn-regulation-type-import-dialog',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CdtnnFileUploadComponent,
    CmmButtonComponent,
    CmmProgressBarComponent,
    CmmTextDirective,
  ],
  templateUrl: './regulation-type-import-dialog.component.html',
  styleUrl: './regulation-type-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RegulationTypeImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly service = inject(RegulationTypeService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly dialogService = inject(CommonDialogService);

  readonly maxSizeMb = 10;
  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly isUploading = signal(false);
  readonly uploadProgress = signal(0);
  readonly importResult = signal<ImportResult | null>(null);

  /**
   * Cập nhật danh sách file từ cdtnn-file-upload (tự chặn định dạng / dung lượng sai).
   */
  onFilesChange(files: File[]): void {
    this.files.set(files);
    this.importResult.set(null);
  }

  /**
   * Thực hiện import file lên server (có bước xác nhận).
   */
  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.isUploading()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('regulationType.import.confirmTitle'),
        description: this.translate.instant('regulationType.import.confirmDesc', { fileName: file.name }),
        iconType: DIALOG_ICON_ENUM.INFO,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (confirmRef: DynamicDialogRef) => {
          confirmRef.close(true);
          this.executeImport(file);
        },
        closeHandler: (confirmRef: DynamicDialogRef) => confirmRef.close(false),
      })
      .subscribe();
  }

  private executeImport(file: File): void {
    this.isUploading.set(true);
    this.uploadProgress.set(0);

    this.service.importFromExcel(file).subscribe({
      next: (result) => {
        this.uploadProgress.set(100);
        this.isUploading.set(false);
        this.importResult.set(result);

        if (result.failed === 0) {
          this.toast.success(
            this.translate.instant('regulationType.import.success', {
              count: result.success,
            }),
          );
          // Đóng dialog sau 2 giây
          setTimeout(() => this.dialogRef.close(true), 2000);
        } else {
          // Tự động tải file Excel log chứa danh sách lỗi (cột gốc + cột thông báo lỗi)
          if (result.fileContent) {
            this.downloadLogFile(result.fileContent, result.fileName || 'log_import_QCVN_TCVN.xlsx');
          }
          this.toast.warn(
            this.translate.instant('regulationType.import.partialSuccess', {
              success: result.success,
              failed: result.failed,
            }),
          );
        }
      },
      error: (err) => {
        this.uploadProgress.set(0);
        this.isUploading.set(false);
        this.toast.error(err?.error?.message || this.translate.instant('regulationType.import.failed'));
      },
    });
  }

  /**
   * Tự động tải file Excel log kết quả import (Base64) về máy người dùng.
   */
  private downloadLogFile(base64Content: string, fileName: string): void {
    try {
      const byteCharacters = atob(base64Content);
      const byteNumbers = new Array(byteCharacters.length);
      for (let i = 0; i < byteCharacters.length; i++) {
        byteNumbers[i] = byteCharacters.codePointAt(i) ?? 0;
      }
      const byteArray = new Uint8Array(byteNumbers);
      const blob = new Blob([byteArray], {
        type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = fileName;
      link.click();
      window.URL.revokeObjectURL(url);
    } catch (e) {
      console.error('Failed to download import log file', e);
    }
  }

  /**
   * Tải file mẫu Excel.
   */
  downloadTemplate(): void {
    this.service.downloadImportTemplate().subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'regulation_type_template.xlsx';
        link.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        this.toast.error(this.translate.instant('regulationType.import.templateDownloadFailed'));
      },
    });
  }

  /**
   * Đóng dialog.
   */
  handleCancel(): void {
    this.dialogRef.close(false);
  }
}
