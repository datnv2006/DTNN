import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmMessageComponent,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import { GOODS_COMPONENT_TEMPLATE_FILE } from '../../constants/goods-component.const';
import { GoodsComponentImportDialogData, GoodsComponentImportResult } from '../../dto/goods-component.dto';
import { GoodsComponentService } from '../../services/goods-component.service';

/** Dòng lỗi theo dòng dữ liệu của backend bắt đầu bằng "Dòng N" (Row/Line N khi đổi ngôn ngữ). */
const ROW_ERROR_PATTERN = /^(Dòng|Row|Line)\s*\d+/i;
/** Backend chỉ trả tối đa 20 lỗi đầu tiên. */
const MAX_ERRORS_SHOWN = 20;

interface ImportErrorBox {
  title: string;
  items: string[];
}

/**
 * Popup Nhập dữ liệu từ file (Danh_muc_phu_kien.md §3.4). Vùng chọn file dùng `cdtnn-file-upload` của core
 * (kiểm tra .xlsx/.xls + dung lượng); kiểm tra cột/dữ liệu do backend làm, all-or-nothing.
 */
@Component({
  selector: 'dtnn-goods-component-import-dialog',
  standalone: true,
  imports: [
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmMessageComponent,
    CdtnnFileUploadComponent,
  ],
  templateUrl: './goods-component-import-dialog.component.html',
  styleUrl: './goods-component-import-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsComponentImportDialogComponent {
  private readonly service = inject(GoodsComponentService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly data = inject(DynamicDialogConfig).data as GoodsComponentImportDialogData;

  readonly componentType = this.data.componentType;
  readonly maxSizeMb = 20;

  readonly files = signal<File[]>([]);
  readonly selectedFile = computed(() => this.files()[0] ?? null);
  readonly errorBox = signal<ImportErrorBox | null>(null);
  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);

  /** Đổi/bỏ file thì xóa lỗi của lần nhập trước. */
  onFilesChange(): void {
    this.errorBox.set(null);
  }

  handleDownloadTemplate(): void {
    if (this.downloadingTemplate() || this.uploading()) {
      return;
    }
    this.downloadingTemplate.set(true);

    this.service
      .downloadImportTemplate(this.data.componentType)
      .pipe(finalize(() => this.downloadingTemplate.set(false)))
      .subscribe({
        next: (blob: Blob) => saveAs(blob, GOODS_COMPONENT_TEMPLATE_FILE[this.data.componentType]),
        error: () => this.errorBox.set({ title: this.translate.instant('goodsComponent.import.templateError'), items: [] }),
      });
  }

  handleImport(): void {
    const file = this.selectedFile();
    if (!file || this.uploading()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('goodsComponent.import.confirmTitle'),
        description: this.translate.instant('goodsComponent.import.confirmDesc', { fileName: file.name }),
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

  handleCancel(): void {
    if (!this.uploading()) {
      this.dialogRef.close(null);
    }
  }

  private executeImport(file: File): void {
    this.uploading.set(true);
    this.errorBox.set(null);

    this.service
      .importExcel(this.data.componentType, file)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        next: (result: GoodsComponentImportResult) => {
          this.dialogRef.close({ importedCount: result?.successRows ?? null });
        },
        // Có lỗi ở bất kỳ dòng nào backend trả 400 kèm danh sách lỗi, không ghi gì.
        error: (error: HttpErrorResponse) => this.errorBox.set(this.toErrorBox(error?.error)),
      });
  }

  private toErrorBox(body: unknown): ImportErrorBox {
    const payload = body as { data?: Partial<GoodsComponentImportResult>; errors?: unknown; message?: unknown } | null;
    const errors = [payload?.data?.errors, payload?.errors]
      .find((value): value is string[] => Array.isArray(value))
      ?.map((item) => String(item).trim())
      .filter((item) => item.length > 0);

    if (!errors?.length) {
      const message = typeof payload?.message === 'string' && payload.message.trim() ? payload.message : null;
      return { title: message ?? this.translate.instant('goodsComponent.import.failed'), items: [] };
    }

    // Không phải lỗi theo dòng: dòng đầu là tiêu đề do backend đặt ("File chưa đúng định dạng"
    // + cột thiếu / cột lạ, hoặc một thông báo chung như "File không có dữ liệu").
    if (!ROW_ERROR_PATTERN.test(errors[0])) {
      return { title: errors[0], items: errors.slice(1) };
    }

    const items =
      errors.length >= MAX_ERRORS_SHOWN
        ? [...errors, this.translate.instant('goodsComponent.import.tooManyErrors', { max: MAX_ERRORS_SHOWN })]
        : errors;
    return { title: this.translate.instant('goodsComponent.import.dataInvalid'), items };
  }
}
