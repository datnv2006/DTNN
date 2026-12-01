import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';

/**
 * Popup "Ký số" — chỉ bắt buộc nhập Mã PIN không rỗng, KHÔNG verify chữ ký số thật, KHÔNG lưu PIN
 * (`quy-uoc-ql-nk.md` §"Phê duyệt": `modalQlNkKySo` chỉ là ô bắt buộc nhập ở FE). Khác
 * `qualityWorkflow.sign.*` (dựng sẵn cho luồng ký số đầy đủ role/chứng thư/USB Token của DocHeader) —
 * dùng lại đúng 2 khóa `sign.title`/`sign.pin` đã có, không thêm khóa i18n mới.
 */
@Component({
  selector: 'dtnn-pin-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './pin-dialog.component.html',
  styleUrl: './pin-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PinDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);

  readonly form = this.fb.group({
    pin: ['', [Validators.required, Validators.maxLength(50)]],
  });

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close(this.form.getRawValue().pin?.trim() ?? '');
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
