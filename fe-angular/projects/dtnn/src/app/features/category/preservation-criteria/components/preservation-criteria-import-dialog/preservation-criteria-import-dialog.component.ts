import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import type { HttpErrorResponse } from '@angular/common/http';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { CdtnnFileUploadComponent, CmmButtonComponent, ToastService } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { ProgressBarModule } from 'primeng/progressbar';
import { PreservationCriteriaService } from '../../services/preservation-criteria.service';

/**
 * Dialog import danh sách loại văn bản từ file Excel/CSV.
 *
 * Hỗ trợ:
 * - Chọn / kéo-thả file và kiểm định dạng (.xlsx, .xls), dung lượng qua cdtnn-file-upload
 * - Hiển thị progress bar khi upload
 * - Hiển thị kết quả import (thành công / thất bại)
 */
@Component({
  selector: 'cdtnn-preservation-criteria-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CdtnnFileUploadComponent, ProgressBarModule],
  templateUrl: './preservation-criteria-import-dialog.component.html',
  styleUrl: './preservation-criteria-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationCriteriaImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly service = inject(PreservationCriteriaService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  /** Dung lượng tối đa mỗi tệp (MB). */
  readonly maxSizeMb = 10;
  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly isUploading = signal(false);

  /** Định dạng / dung lượng sai do `cdtnn-file-upload` tự chặn và báo ngay dưới vùng tải. */
  onFilesChange(files: File[]): void {
    this.files.set(files);
  }

  /**
   * Thực hiện import file lên server.
   */
  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.isUploading()) {
      return;
    }

    this.isUploading.set(true);

    this.service.importFromExcel(file).subscribe({
      next: (response) => {
        this.isUploading.set(false);

        const blob = response.body;
        if (blob) {
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          const today = new Date().toISOString().split('T')[0];
          link.download = `import-result-${today}.xlsx`;
          link.click();
          window.URL.revokeObjectURL(url);
        }

        const hasError = response.headers.get('X-Import-Has-Error') === 'true';
        const created = Number(response.headers.get('X-Import-Created') ?? 0);
        const updated = Number(response.headers.get('X-Import-Updated') ?? 0);
        const failed = Number(response.headers.get('X-Import-Failed') ?? 0);
        if (hasError) {
          this.toast.error(
            this.translate.instant('preservationCriteria.import.hasErrorDetail', { imported: created + updated, failed }),
          );
        } else {
          this.toast.success(
            this.translate.instant('preservationCriteria.import.doneDetail', {
              total: created + updated,
              created,
              updated,
            }),
          );
        }
        
        setTimeout(() => this.dialogRef.close(true), 2000);
      },
      error: (err: unknown) => {
        this.isUploading.set(false);
        void this.errorMessage(err).then((message) =>
          this.toast.error(message || this.translate.instant('preservationCriteria.import.failed')),
        );
      },
    });
  }

  /**
   * Nội dung lỗi từ backend. Request nhập file dùng `responseType: 'blob'` nên thân lỗi có thể là Blob thô
   * (chưa ai parse) — đọc ra text rồi lấy `message`/`detail` từ JSON.
   */
  private async errorMessage(err: unknown): Promise<string> {
    const response = err instanceof SilentHttpError ? err.response : (err as HttpErrorResponse | null);
    let body: unknown = response?.error;
    if (body instanceof Blob) {
      body = await body.text().catch(() => '');
    }
    if (typeof body === 'string') {
      const text = body;
      try {
        body = JSON.parse(text);
      } catch {
        return text;
      }
    }
    const parsed = body as { detail?: string; message?: string; error?: string } | null | undefined;
    return parsed?.detail || parsed?.message || parsed?.error || '';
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
        link.download = 'dm-chi-tieu-so-bq_mau.xlsx';
        link.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        this.toast.error(this.translate.instant('preservationCriteria.import.templateDownloadFailed'));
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
