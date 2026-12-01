import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  CmmTextareaDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';

/**
 * Popup nhập LÝ DO (prototype `#modalReject`) — dùng cho cả "Từ chối" và "Hủy văn bản".
 *
 * Lý do là BẮT BUỘC — backend cũng chặn (`businessMinutes.validation.reject.reasonRequired` /
 * `...cancel.reasonRequired`), chặn thêm ở đây chỉ để người dùng biết ngay thay vì đợi một vòng
 * request.
 *
 * Hai luồng chỉ khác nhau ở NHÃN, không khác logic — truyền khóa i18n qua `data` thay vì nhân bản
 * component, để sửa validate một chỗ là cả hai luồng cùng đúng.
 */
export interface ReasonDialogLabels {
  required?: boolean;
  titleKey?: string;
  reasonKey?: string;
  placeholderKey?: string;
  confirmKey?: string;
  confirmIcon?: string;
  /** Nhãn nút đóng popup (mặc định "Hủy"). */
  closeKey?: string;
  /** Câu báo khi để trống lý do (mặc định "Vui lòng nhập: <nhãn lý do>"). */
  requiredMessageKey?: string;
  /** Số dòng ô lý do (mặc định 4). */
  rows?: number;
  /** Kiểu nút xác nhận (mặc định "danger"). */
  confirmSeverity?: 'danger' | 'primary';
}
@Component({
  selector: 'dtnn-reject-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './reject-dialog.component.html',
  styleUrl: './reject-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RejectDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly labels = (inject(DynamicDialogConfig, { optional: true })?.data ??
    {}) as ReasonDialogLabels;

  readonly titleKey = this.labels.titleKey ?? 'qualityWorkflow.reject.title';
  readonly reasonKey = this.labels.reasonKey ?? 'qualityWorkflow.reject.reason';
  readonly placeholderKey = this.labels.placeholderKey ?? 'qualityWorkflow.reject.reasonPlaceholder';
  readonly confirmKey = this.labels.confirmKey ?? 'qualityWorkflow.action.reject';
  readonly confirmIcon = this.labels.confirmIcon ?? 'pi pi-ban';
  readonly closeKey = this.labels.closeKey ?? 'common.cancel';
  readonly requiredMessageKey = this.labels.requiredMessageKey ?? null;
  readonly required = this.labels.required !== false;
  readonly rows = this.labels.rows ?? 4;
  readonly confirmSeverity = this.labels.confirmSeverity ?? 'danger';

  readonly form = this.fb.group({
    reason: ['', this.required ? [Validators.required, Validators.maxLength(1000)] : [Validators.maxLength(1000)]],
  });

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(this.form.getRawValue().reason?.trim() ?? '');
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
