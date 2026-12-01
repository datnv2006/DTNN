import { ChangeDetectionStrategy, Component, inject, input, type OnDestroy, type OnInit, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CmmButtonComponent, CmmInputText, CmmTextDirective, CmmToggleswitchComponent } from '@cdtnn-core/ui';
import type { SignatureTemplate } from '../../dto/sim-sign.dto';
import { SimSignApiService } from '../../services/sim-sign-api.service';
import { ObjectUrlStore } from '../../utils/object-url-store';
import { simErrorMessage } from '../../utils/sim-sign-error.util';
import {
  CODE_MAX,
  NAME_MAX,
  type TemplateFormErrors,
  toTemplateInput,
  validateTemplateForm,
  validateTemplateImage,
} from '../../utils/signature-template-validation';

/**
 * Form thêm / sửa mẫu chữ ký (ĐT §9.3): tên (bắt buộc ≤100), mã (≤50), rộng/cao (20–1000, trống = theo ảnh),
 * công tắc mặc định, ảnh có xem trước. Kiểm định dạng + dung lượng ở trình duyệt; server vẫn kiểm lại.
 * Khi sửa mà không chọn ảnh mới thì không gửi phần `image` (server giữ ảnh cũ).
 */
@Component({
  selector: 'dtnn-signature-template-form',
  standalone: true,
  imports: [FormsModule, CmmButtonComponent, CmmInputText, CmmTextDirective, CmmToggleswitchComponent],
  templateUrl: './signature-template-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignatureTemplateFormComponent implements OnInit, OnDestroy {
  private readonly api = inject(SimSignApiService);
  private readonly urls = new ObjectUrlStore();

  /** Mẫu đang sửa; `null` = thêm mới. */
  readonly template = input<SignatureTemplate | null>(null);
  /** Ảnh hiện có của mẫu đang sửa (blob URL do dialog cha giữ). */
  readonly currentImageUrl = input<string | null>(null);
  readonly saved = output<SignatureTemplate>();
  readonly cancelled = output<void>();

  readonly nameMax = NAME_MAX;
  readonly codeMax = CODE_MAX;
  readonly name = signal('');
  readonly code = signal('');
  readonly width = signal<number | null>(null);
  readonly height = signal<number | null>(null);
  readonly isDefault = signal(false);
  readonly file = signal<File | null>(null);
  readonly previewUrl = signal<string | null>(null);
  readonly errors = signal<TemplateFormErrors>({});
  readonly serverError = signal<string | null>(null);
  readonly saving = signal(false);

  /** Mở sửa ⇒ nạp giá trị của mẫu vào form. */
  ngOnInit(): void {
    const t = this.template();
    if (t) {
      this.name.set(t.name);
      this.code.set(t.code ?? '');
      this.width.set(t.width);
      this.height.set(t.height);
      this.isDefault.set(t.isDefault);
    }
  }

  get shownImage(): string | null {
    return this.previewUrl() ?? this.currentImageUrl();
  }

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const picked = input.files?.[0] ?? null;
    input.value = '';
    if (!picked) {
      return;
    }
    const problem = validateTemplateImage(picked);
    if (problem) {
      this.errors.update((e) => ({ ...e, image: problem }));
      return;
    }
    this.urls.revokeAll();
    this.file.set(picked);
    this.previewUrl.set(this.urls.add(picked));
    this.errors.update(({ image, ...rest }) => rest);
  }

  toNumber(raw: string): number | null {
    return raw.trim() === '' ? null : Number(raw);
  }

  submit(): void {
    const value = {
      name: this.name(),
      code: this.code(),
      width: this.width(),
      height: this.height(),
      isDefault: this.isDefault(),
    };
    const errors = validateTemplateForm(value, this.file() !== null || this.template() !== null);
    this.errors.set(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    this.saving.set(true);
    this.serverError.set(null);
    this.api.saveTemplate(toTemplateInput(value), this.file(), this.template()?.id).subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.saved.emit(saved);
      },
      error: (e) => {
        this.saving.set(false);
        this.serverError.set(simErrorMessage(e));
      },
    });
  }

  ngOnDestroy(): void {
    this.urls.revokeAll();
  }
}
