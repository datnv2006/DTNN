import { HttpResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { StrategicService } from '../../services/strategic.service';

interface ImportSummary {
  totalRows: number;
  successCount: number;
  errorCount: number;
  errorDetails: string[];
}

@Component({
  selector: 'cdtnn-strategic-import-dialog',
  standalone: true,
  imports: [TranslatePipe, CmmHeadingDirective, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './strategic-import-dialog.component.html',
  styleUrl: './strategic-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StrategicImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly service = inject(StrategicService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly maxSizeMb = 20;
  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly errorMessage = signal<string | null>(null);
  readonly importing = signal(false);
  readonly importSummary = signal<ImportSummary | null>(null);
  readonly hasSuccess = signal(false);

  onFilesChange(files: File[]): void {
    this.files.set(files);
    this.errorMessage.set(null);
    this.importSummary.set(null);
  }

  clearFile(): void {
    this.files.set([]);
    this.errorMessage.set(null);
    this.importSummary.set(null);
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.importing()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('strategic.import.confirmTitle'),
        description: this.translate.instant('strategic.import.confirmDesc', { fileName: file.name }),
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
    this.importing.set(true);
    this.errorMessage.set(null);

    this.service.importExcel(file).subscribe({
      next: (response: HttpResponse<Blob>) => {
        this.importing.set(false);

        const totalRows = Number(response.headers.get('x-total-rows') || 0);
        const successCount = Number(response.headers.get('x-success-count') || 0);
        const errorCount = Number(response.headers.get('x-error-count') || 0);
        const rawMessage = response.headers.get('x-status-message');
        const statusMessage = rawMessage ? decodeURIComponent(rawMessage.replaceAll('+', ' ')) : null;
        const rawDetails = response.headers.get('x-error-details');
        const errorDetails = rawDetails
          ? decodeURIComponent(rawDetails.replaceAll('+', ' ')).split('|||')
          : [];

        if (successCount > 0) {
          this.hasSuccess.set(true);
        }

        if (errorCount === 0) {
          this.toastService.success(
            statusMessage || this.translate.instant('strategic.message.importSuccessCount', { count: successCount }),
          );
          this.dialogRef.close(true);
        } else {
          this.importSummary.set({ totalRows, successCount, errorCount, errorDetails });
        }
      },
      error: async (error) => {
        this.importing.set(false);
        let message = this.translate.instant('strategic.message.importError');
        if (error?.error instanceof Blob) {
          try {
            const text = await error.error.text();
            const body = JSON.parse(text);
            message = this.translate.instant(body.detail ?? body.title ?? body.message ?? message);
          } catch {
            // Keep the translated fallback for non-JSON responses.
          }
        } else if (error?.error) {
          message = this.translate.instant(error.error.detail ?? error.error.title ?? error.error.message ?? message);
        }
        this.errorMessage.set(message);
      },
    });
  }

  downloadTemplate(): void {
    this.service.downloadTemplate().subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'Mau_Chien_Luoc.xlsx';
        link.click();
        window.URL.revokeObjectURL(url);
        this.toastService.success(this.translate.instant('strategic.import.downloadTemplateSuccess'));
      },
      error: () => {
        this.toastService.error(this.translate.instant('strategic.import.downloadTemplateError'));
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(this.hasSuccess());
  }
}
