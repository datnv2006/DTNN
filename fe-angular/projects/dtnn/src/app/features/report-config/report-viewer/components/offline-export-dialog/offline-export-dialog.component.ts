import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  CmmTextareaDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { OFFLINE_NOTE_MAX_LENGTH } from '../../constants/report-viewer.const';

/** Dialog nhập ghi chú trước khi đẩy yêu cầu vào hàng đợi xuất nền. */
@Component({
  selector: 'cdtnn-offline-export-dialog',
  standalone: true,
  imports: [
    CmmTextareaDirective,
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmTextDirective,
  ],
  templateUrl: './offline-export-dialog.component.html',
  styleUrl: '../../../shared/styles/report-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OfflineExportDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  readonly maxLength = OFFLINE_NOTE_MAX_LENGTH;
  readonly format = (this.dialogConfig.data as { format?: string } | undefined)?.format ?? '';

  readonly form = this.fb.group({
    note: [''],
  });

  handleSubmit(): void {
    this.dialogRef.close({ note: this.form.getRawValue().note?.trim() ?? '' });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
