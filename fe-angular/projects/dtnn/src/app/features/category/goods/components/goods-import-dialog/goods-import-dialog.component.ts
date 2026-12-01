import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import { saveAs } from 'file-saver';
import { GoodsService } from '../../services/goods.service';

interface GoodsImportResponse {
  totalRows?: number;
  successRows?: number;
  errorRows?: number;
  successCount?: number;
  errorCount?: number;
  addedRows?: number;
  updatedRows?: number;
  skippedRows?: number;
  errorMessages?: string[];
  fileContent?: string;
  fileName?: string;
}

@Component({
  selector: 'cdtnn-goods-import-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CdtnnFileUploadComponent],
  templateUrl: './goods-import-dialog.component.html',
  styleUrl: './goods-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsImportDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly service = inject(GoodsService);
  private readonly translate = inject(TranslateService);

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly importing = signal(false);
  readonly downloadingTemplate = signal(false);
  readonly errorMessage = signal<string | null>(null);

  onFilesChange(files: File[]): void {
    this.errorMessage.set(null);
    this.files.set(files.slice(0, 1));
  }

  handleDownloadTemplate(): void {
    if (this.downloadingTemplate() || this.importing()) {
      return;
    }
    this.downloadingTemplate.set(true);
    this.errorMessage.set(null);
    this.service
      .downloadTemplate()
      .pipe(finalize(() => this.downloadingTemplate.set(false)))
      .subscribe({
        next: (blob) => saveAs(blob, 'mau-nhap-danh-muc-hang-hoa-dtqg.xlsx'),
        error: () => undefined,
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.importing()) {
      if (!file) {
        this.errorMessage.set(this.translate.instant('goods.import.fileRequired'));
      }
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goods.import.confirmTitle'),
        description: this.translate.instant('goods.import.confirmDesc', { fileName: file.name }),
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
    this.service
      .importExcel(file)
      .pipe(finalize(() => this.importing.set(false)))
      .subscribe({
        next: (response) => {
          const result = this.unwrapResponse(response);
          this.downloadLog(result);
          this.showImportToast(result);
          this.dialogRef.close(true);
        },
        error: (error) => {
          const result = this.unwrapResponse(error);
          this.downloadLog(result);
          this.showImportToast(result);
          this.dialogRef.close(false);
        },
      });
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }

  private showImportToast(result: GoodsImportResponse): void {
    const totalRows = Number(result.totalRows ?? 0);
    const successRows = Number(result.successRows ?? result.successCount ?? 0);
    const errorRows = Number(result.errorRows ?? result.errorCount ?? 0);
    const errorDetails = result.errorMessages?.filter(Boolean) ?? [];

    if (errorRows > 0) {
      this.toastService.error(
        this.translate.instant('goods.import.importFailed', {
          totalRows,
          successRows,
          errorRows,
        }),
        errorDetails.join('\n'),
      );
      return;
    }

    this.toastService.success(
      this.translate.instant('goods.import.importSuccess', {
        totalRows,
        successRows,
      }),
    );
  }

  private unwrapResponse(response: unknown): GoodsImportResponse {
    const source = response instanceof HttpErrorResponse ? response.error : response;
    if (!source || typeof source !== 'object') {
      return {};
    }

    const candidate = source as Record<string, unknown>;
    const wrappedData = candidate['data'];
    return wrappedData && typeof wrappedData === 'object'
      ? (wrappedData as GoodsImportResponse)
      : (candidate as GoodsImportResponse);
  }

  private downloadLog(result: GoodsImportResponse): void {
    if (!result.fileContent) {
      return;
    }
    try {
      const bytes = Uint8Array.from(atob(result.fileContent), (character) => character.codePointAt(0) ?? 0);
      saveAs(
        new Blob([bytes], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        result.fileName || 'log_import_hang_hoa.xlsx',
      );
    } catch {
      this.errorMessage.set(this.translate.instant('goods.import.logDownloadFailed'));
    }
  }
}