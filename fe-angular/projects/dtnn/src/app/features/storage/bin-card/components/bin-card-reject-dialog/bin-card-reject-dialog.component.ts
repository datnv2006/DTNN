import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  CmmTextareaDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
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
export interface BinCardReasonDialogLabels {
  required?: boolean;
  titleKey?: string;
  reasonKey?: string;
  placeholderKey?: string;
  confirmKey?: string;
  confirmIcon?: string;
  /** Câu xác nhận hiện đầu popup (vd Hủy chứng từ); bỏ trống thì không hiện. */
  messageKey?: string;
  /** Nhãn nút đóng popup; mặc định "Hủy" (`common.cancel`). */
  closeKey?: string;
  /** Số phiếu của thẻ — hiện ở dòng Chứng từ phía trên ô lý do; bỏ trống thì không hiện dòng này. */
  documentNo?: string | null;
  /** true (mặc định): "Chứng từ: <số> (thẻ kho)" như popup Từ chối; false: chỉ số phiếu như popup Hủy chứng từ (prototype). */
  documentWithLabel?: boolean;
}
@Component({
  selector: 'dtnn-bin-card-reject-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './bin-card-reject-dialog.component.html',
  styleUrl: './bin-card-reject-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BinCardRejectDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly labels = (inject(DynamicDialogConfig, { optional: true })?.data ??
    {}) as BinCardReasonDialogLabels;

  readonly titleKey = this.labels.titleKey ?? 'qualityWorkflow.reject.title';
  readonly reasonKey = this.labels.reasonKey ?? 'qualityWorkflow.reject.reason';
  readonly placeholderKey = this.labels.placeholderKey ?? 'qualityWorkflow.reject.reasonPlaceholder';
  readonly confirmKey = this.labels.confirmKey ?? 'qualityWorkflow.action.reject';
  readonly confirmIcon = this.labels.confirmIcon ?? 'pi pi-ban';
  readonly required = this.labels.required !== false;
  readonly documentNo = this.labels.documentNo ?? '';
  readonly documentLabel = this.translate.instant('qualityWorkflow.sign.binCardLabel');
  readonly documentWithLabel = this.labels.documentWithLabel !== false;
  readonly messageKey = this.labels.messageKey ?? null;
  readonly closeKey = this.labels.closeKey ?? 'common.cancel';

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
