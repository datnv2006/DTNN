import { HttpErrorResponse } from '@angular/common/http';
import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  ViewChild,
  computed,
  inject,
  signal,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { GOODS_COMPONENT_MAX_LENGTH } from '../../constants/goods-component.const';
import {
  GoodsComponentFormDialogData,
  GoodsComponentFormDialogResult,
  GoodsComponentRequest,
} from '../../dto/goods-component.dto';
import { GoodsComponentService } from '../../services/goods-component.service';

/** Mã/Tên chỉ toàn khoảng trắng coi như trống (khi đó `required` của Angular vẫn tính là có giá trị). */
const notBlank = (control: { value: unknown }) => {
  const value = typeof control.value === 'string' ? control.value : '';
  return value.trim() ? null : { required: true };
};

/**
 * Popup Thêm mới / Cập nhật / Chi tiết (Danh_muc_phu_kien.md §3.2). Không có ô Trạng thái.
 * Lỗi inline dưới ô do `cmmValidation` của core vẽ (bắt buộc, vượt ký tự, mã trùng).
 */
@Component({
  selector: 'dtnn-goods-component-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './goods-component-form-dialog.component.html',
  styleUrl: './goods-component-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsComponentFormDialogComponent implements AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(GoodsComponentService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly data = inject(DynamicDialogConfig).data as GoodsComponentFormDialogData;

  @ViewChild('codeInput') private readonly codeInput?: ElementRef<HTMLInputElement>;
  @ViewChild('nameInput') private readonly nameInput?: ElementRef<HTMLInputElement>;

  readonly mode = this.data.mode;
  readonly isView = this.mode === 'view';
  readonly isEdit = this.mode === 'edit';

  readonly componentType = this.data.componentType;
  /** Tên loại viết thường dùng trong tiêu đề: "Thêm mới phụ kiện". */
  readonly typeLower = this.translate.instant(`goodsComponent.typeLower.${this.data.componentType}`);
  readonly titleKey = `goodsComponent.form.${this.mode}`;

  /** Dạng "Tên (Mã)" của nút cây mà bản ghi gắn vào — chỉ đọc. */
  readonly goodsLabel = this.buildGoodsLabel();

  readonly submitting = signal(false);
  /** Mã vừa bị backend báo trùng; rỗng = chưa có lỗi trùng. */
  private readonly duplicateCode = signal('');

  /** Câu lỗi riêng của ô Mã; `maxlength` để core dùng câu chung của hệ thống. */
  readonly codeMessages = computed(() => ({
    required: this.translate.instant('goodsComponent.validation.codeRequired'),
    duplicate: this.translate.instant('goodsComponent.validation.codeDuplicate', { code: this.duplicateCode() }),
  }));
  readonly nameMessages = { required: this.translate.instant('goodsComponent.validation.nameRequired') };

  readonly form = this.fb.nonNullable.group({
    code: this.fb.nonNullable.control(
      { value: this.data.editData?.code ?? '', disabled: this.isEdit || this.isView },
      [notBlank, Validators.maxLength(GOODS_COMPONENT_MAX_LENGTH.code)],
    ),
    name: this.fb.nonNullable.control({ value: this.data.editData?.name ?? '', disabled: this.isView }, [
      notBlank,
      Validators.maxLength(GOODS_COMPONENT_MAX_LENGTH.name),
    ]),
  });

  ngAfterViewInit(): void {
    // Mở popup: con trỏ vào ô đầu tiên nhập được.
    setTimeout(() => (this.isEdit ? this.nameInput : this.codeInput)?.nativeElement.focus());
  }

  handleSubmit(): void {
    if (this.isView || this.submitting()) {
      return;
    }

    // Lỗi bắt buộc / vượt ký tự hiện ngay dưới ô.
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      return;
    }

    const raw = this.form.getRawValue();
    const code = raw.code.trim();
    const name = raw.name.trim();

    const payload: GoodsComponentRequest = {
      componentType: this.data.componentType,
      goodsId: this.isEdit ? this.data.editData!.goodsId : this.data.selection!.id,
      code,
      name,
    };

    this.submitting.set(true);

    const request$ = this.isEdit
      ? this.service.update({ ...payload, id: this.data.editData!.id })
      : this.service.create(payload);

    request$.subscribe({
      next: () => {
        this.submitting.set(false);
        const result: GoodsComponentFormDialogResult = { savedMode: this.isEdit ? 'edit' : 'add' };
        this.dialogRef.close(result);
      },
      error: (error: HttpErrorResponse) => {
        this.submitting.set(false);
        if (this.isDuplicateCodeError(error)) {
          this.duplicateCode.set(code);
          // Lỗi gắn vào ô Mã; tự mất khi người dùng sửa mã (Angular tính lại validity).
          this.form.controls.code.setErrors({ duplicate: true });
          this.form.controls.code.markAsTouched();
        }
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private isDuplicateCodeError(error: HttpErrorResponse): boolean {
    const body = error?.error as { detail?: string; message?: string; error?: string } | undefined;
    const text = String(body?.detail ?? body?.message ?? body?.error ?? '').toLowerCase();
    return error?.status === 409 || text.includes('đã tồn tại') || text.includes('duplicate');
  }

  private buildGoodsLabel(): string {
    const edit = this.data.editData;
    if (edit) {
      return edit.goodsName ? `${edit.goodsName} (${edit.goodsCode ?? ''})` : (edit.goodsCode ?? '');
    }
    const selection = this.data.selection;
    return selection ? `${selection.name} (${selection.code})` : '';
  }
}
