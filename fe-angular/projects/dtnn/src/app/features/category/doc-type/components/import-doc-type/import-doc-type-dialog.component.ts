import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  ViewChild,
  inject,
  signal,
} from '@angular/core';

import { CommonModule } from '@angular/common';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import { saveAs } from 'file-saver';

import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';

import { DocTypeService } from '../../services/doc-type.service';

const TEMPLATE_FILE_NAME = 'Mau-nhap-danh-muc-chung-tu.xlsx';
const FILE_FORMAT_ERROR = 'Chỉ nhận file Excel định dạng .xlsx hoặc .xls';
const DEFAULT_IMPORT_ERROR = 'Nhập dữ liệu thất bại. Vui lòng kiểm tra file và thử lại.';

/** Hộp lỗi: tiêu đề + danh sách dòng lỗi (backend trả `Tiêu đề\n- lỗi\n- lỗi…`). */
interface ImportErrorBox {
  title: string;
  items: string[];
}

@Component({
  selector: 'cdtnn-import-doc-type-dialog',
  standalone: true,
  imports: [CommonModule, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './import-doc-type-dialog.component.html',
  styleUrl: './import-doc-type-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ImportDocTypeDialogComponent {
  private readonly docTypeService = inject(DocTypeService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);

  @ViewChild('fileInput')
  private fileInput?: ElementRef<HTMLInputElement>;

  readonly maxSizeMb = 20;

  readonly selectedFile = signal<File | null>(null);
  /** Sai định dạng / quá dung lượng: báo ngay dưới vùng chọn file và vô hiệu nút Nhập dữ liệu. */
  readonly fileError = signal<string | null>(null);
  /** Lỗi do backend kiểm tra cột / dữ liệu (all-or-nothing). */
  readonly errorBox = signal<ImportErrorBox | null>(null);

  readonly uploading = signal(false);
  readonly downloadingTemplate = signal(false);

  // ============================================================
  // CHỌN / BỎ FILE
  // ============================================================

  handleChooseFile(): void {
    if (!this.uploading()) {
      this.fileInput?.nativeElement.click();
    }
  }

  handleFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];

    if (file) {
      this.setSelectedFile(file);
    }

    // Cho phép chọn lại cùng một file.
    input.value = '';
  }

  private setSelectedFile(file: File): void {
    if (this.uploading()) {
      return;
    }

    this.clearErrors();
    this.selectedFile.set(file);

    const name = file.name.toLowerCase();

    if (!name.endsWith('.xlsx') && !name.endsWith('.xls')) {
      this.fileError.set(FILE_FORMAT_ERROR);
      return;
    }

    if (file.size > this.maxSizeMb * 1024 * 1024) {
      this.fileError.set(`Dung lượng file không được vượt quá ${this.maxSizeMb} MB`);
    }
  }

  handleRemoveFile(event?: Event): void {
    event?.preventDefault();
    event?.stopPropagation();

    if (this.uploading()) {
      return;
    }

    this.selectedFile.set(null);
    this.clearErrors();
  }

  handleDragOver(event: DragEvent): void {
    event.preventDefault();
    event.stopPropagation();
  }

  handleDrop(event: DragEvent): void {
    event.preventDefault();
    event.stopPropagation();

    const file = event.dataTransfer?.files?.[0];

    if (file) {
      this.setSelectedFile(file);
    }
  }

  formatFileSize(size: number): string {
    if (size < 1024) {
      return `${size} B`;
    }

    if (size < 1024 * 1024) {
      return `${(size / 1024).toFixed(1)} KB`;
    }

    return `${(size / (1024 * 1024)).toFixed(1)} MB`;
  }

  private clearErrors(): void {
    this.fileError.set(null);
    this.errorBox.set(null);
  }

  // ============================================================
  // TẢI FILE MẪU
  // ============================================================

  handleDownloadTemplate(): void {
    if (this.downloadingTemplate()) {
      return;
    }

    this.downloadingTemplate.set(true);

    this.docTypeService
      .downloadTemplate()
      .pipe(finalize(() => this.downloadingTemplate.set(false)))
      .subscribe({
        next: (blob: Blob) => saveAs(blob, TEMPLATE_FILE_NAME),
        error: (error: unknown) => {
          console.error('Lỗi tải file mẫu danh mục chứng từ', error);
          this.errorBox.set({
            title: 'Không thể tải file mẫu. Vui lòng thử lại sau.',
            items: [],
          });
        },
      });
  }

  // ============================================================
  // NHẬP DỮ LIỆU
  // ============================================================

  handleImport(): void {
    const file = this.selectedFile();

    if (!file || this.uploading() || this.fileError()) {
      return;
    }

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'Xác nhận nhập dữ liệu',
        description: `Bạn có chắc chắn muốn nhập dữ liệu từ file "${file.name}" không?`,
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

  /**
   * Việc kiểm tra cột + dữ liệu (§5.3) do backend làm theo kiểu all-or-nothing: có lỗi ở bất kỳ dòng nào
   * thì không ghi gì và trả về hộp lỗi. Lỗi lấy từ message backend, FE không tự kiểm tra thêm.
   */
  private executeImport(file: File): void {
    if (this.uploading()) {
      return;
    }

    this.uploading.set(true);
    this.clearErrors();

    this.docTypeService
      .importExcel(file)
      .pipe(finalize(() => this.uploading.set(false)))
      .subscribe({
        next: (response: unknown) => {
          const data = (response as { data?: unknown } | null)?.data ?? response;

          // Backend trả danh sách bản ghi đã nhập.
          const importedCount = Array.isArray(data) ? data.length : null;

          this.dialogRef.close({ importedCount });
        },
        error: (error: { error?: unknown }) => {
          console.error('Lỗi import danh mục chứng từ', error);
          this.errorBox.set(this.toErrorBox(error?.error));
        },
      });
  }

  /** Tách thông báo `Tiêu đề\n- lỗi 1\n- lỗi 2` của backend thành tiêu đề + danh sách. */
  private toErrorBox(body: unknown): ImportErrorBox {
    const raw = this.extractMessage(body);

    const lines = (raw ?? '')
      .split(/\r?\n/)
      .map((line) => line.replace(/^\s*-\s*/, '').trim())
      .filter((line) => line.length > 0);

    if (lines.length === 0) {
      return { title: DEFAULT_IMPORT_ERROR, items: [] };
    }

    const [title, ...items] = lines;

    return { title, items };
  }

  private extractMessage(body: unknown): string | null {
    if (typeof body === 'string') {
      return body;
    }

    if (body && typeof body === 'object') {
      const { detail, message, data } = body as Record<string, unknown>;

      for (const value of [detail, message, data]) {
        if (typeof value === 'string' && value.trim()) {
          return value;
        }
      }
    }

    return null;
  }

  // ============================================================
  // HỦY
  // ============================================================

  handleCancel(): void {
    if (!this.uploading()) {
      this.dialogRef.close(null);
    }
  }
}
