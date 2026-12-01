import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';

/**
 * Popup xác nhận ký CLGNK; PIN bắt buộc và chỉ được gửi trong request ký, không lưu ở trình duyệt.
 *
 * Loại chữ ký số / Chứng thư số chỉ hiển thị, cố định "USB Token" và "Chứng thư số mặc định của người ký" như màn Sổ
 * theo dõi bảo quản: App chưa có API danh sách chứng thư số của người ký nên chưa có nguồn thật. Hai giá trị này không
 * gửi lên backend.
 */
@Component({
  selector: 'dtnn-sign-approve-dialog',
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
  templateUrl: './sign-approve-dialog.component.html',
  styleUrl: './sign-approve-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignApproveDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  readonly signType = computed(() => this.translate.instant('qualityWorkflow.sign.typeUsbToken'));

  readonly form = this.fb.group({
    pin: ['', [Validators.required, Validators.maxLength(50)]],
  });

  readonly certificate = computed(() => this.translate.instant('qualityWorkflow.sign.certificateDefault'));

  handleSubmit(): void {
    const pin = this.form.getRawValue().pin?.trim();
    if (this.form.invalid || !pin) {
      this.form.controls.pin.setErrors({ required: true });
      this.form.markAllAsTouched();
      return;
    }
    this.form.reset();
    this.dialogRef.close({ pin });
  }

  handleCancel(): void {
    this.form.reset();
    this.dialogRef.close(null);
  }
}
