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
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { StockCardDocDialogData } from '../../dto/stock-card-common.dto';

/**
 * Popup "Hủy chứng từ" (the-kiem-ke.md §"Popup luồng duyệt", prototype `modalQlNkHuy`) — khung chứng từ + câu xác nhận
 * + lý do hủy bắt buộc, backend ghi ngày hủy.
 */
@Component({
  selector: 'dtnn-stock-card-cancel-dialog',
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
  templateUrl: './stock-card-cancel-dialog.component.html',
  styleUrl: './stock-card-cancel-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardCancelDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly data = (inject(DynamicDialogConfig, { optional: true })?.data ?? {}) as StockCardDocDialogData;

  readonly documentSummary = this.data.documentSummary ?? '';
  readonly documentLabel = this.translate.instant('qualityWorkflow.sign.stockCardLabel');

  readonly form = this.fb.group({
    reason: ['', [Validators.required, Validators.maxLength(1000)]],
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
