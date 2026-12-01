import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  viewChild,
} from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { CmmButtonComponent, CmmHeadingDirective, CmmTextareaDirective, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { REASON_DIALOG_TEXT, REASON_MAX_LENGTH, ReasonKind } from '../../constants/rice-receipt.const';

/** Dữ liệu truyền vào popup: loại lý do cần nhập. */
export interface ReasonDialogData {
  kind: ReasonKind;
}

/** Lý do chỉ gồm khoảng trắng coi như chưa nhập. */
const notBlank = (control: AbstractControl): ValidationErrors | null =>
  typeof control.value === 'string' && control.value.trim() ? null : { required: true };

/**
 * Popup **Lý do từ chối** / **Lý do hủy** của màn Báo cáo chất lượng gạo nhập kho (BA chung, nút Từ chối / Hủy):
 * lý do bắt buộc, tối đa 500 ký tự. Bấm Đồng ý thì đóng popup và trả `{ reason }` đã bỏ khoảng trắng hai đầu; bấm
 * Hủy / ✕ / Esc thì đóng, không trả gì. Câu xác nhận và gọi API nằm ở `RiceReceiptFacade`.
 */
@Component({
  selector: 'dtnn-quality-report-reason-dialog',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, TranslatePipe, CmmHeadingDirective, CmmTextareaDirective,
    CmmButtonComponent, CmmTextDirective],
  templateUrl: './reason-dialog.component.html',
  styleUrl: './reason-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReasonDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = inject(DynamicDialogConfig).data as ReasonDialogData | undefined;
  private readonly reasonInput = viewChild<ElementRef<HTMLTextAreaElement>>('reasonInput');

  readonly maxLength = REASON_MAX_LENGTH;
  /** Khóa từ điển của tiêu đề, nhãn, gợi ý và thông báo thiếu lý do theo loại popup. */
  readonly text = REASON_DIALOG_TEXT[this.data?.kind ?? 'reject'];

  readonly form = this.fb.group({
    reason: ['', [notBlank, Validators.maxLength(REASON_MAX_LENGTH)]],
  });

  constructor() {
    // Mở popup thì con trỏ vào ngay ô lý do (popup có nút ✕ đứng trước).
    afterNextRender(() => this.reasonInput()?.nativeElement.focus());
  }

  /** Ô lý do đang báo thiếu: chỉ hiện sau khi người dùng đã chạm vào ô hoặc bấm Đồng ý. */
  get showRequired(): boolean {
    const control = this.form.controls.reason;
    return control.touched && control.hasError('required');
  }

  /** Nút Đồng ý: thiếu lý do thì báo ngay trong popup và giữ popup mở. */
  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.dialogRef.close({ reason: (this.form.getRawValue().reason ?? '').trim() });
  }

  /** Nút Hủy / ✕: đóng popup, không thao tác. */
  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
