import { Directive, ElementRef, forwardRef, inject, input } from '@angular/core';
import { type ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { formatNumber } from '@utils/format-number';

/**
 * Ô nhập SỐ NGUYÊN dương (Số tồn kho / Đơn giá) trên `<input>` thường: tự định dạng `99.999.999` khi gõ, tối đa
 * {@link maxDigits} chữ số.
 *
 * Dùng ô thường thay vì `cmm-inputnumber` vì ô của thư viện chỉ báo giá trị về form qua sự kiện gõ phím — dán, tự điền và
 * chọn gợi ý của trình duyệt đổi chữ trong ô mà form không biết. Ở đây mọi `input` / `change` đều được đọc ngay, nên các
 * cách nhập đó đều cập nhật form (và Giá trị) tức thì. Giữ nguyên con trỏ khi định dạng lại.
 */
@Directive({
  selector: 'input[dtnnAmountInput]',
  standalone: true,
  host: {
    inputmode: 'numeric',
    '(input)': 'handleInput()',
    '(change)': 'handleInput()',
    '(blur)': 'onTouched()',
  },
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => AmountInputDirective), multi: true }],
})
export class AmountInputDirective implements ControlValueAccessor {
  private readonly element = inject<ElementRef<HTMLInputElement>>(ElementRef).nativeElement;

  /** Số chữ số tối đa (BA: tối đa 8 chữ số ⇒ 99.999.999). */
  readonly maxDigits = input(8);

  private onChange: (value: number | null) => void = () => undefined;
  protected onTouched: () => void = () => undefined;

  writeValue(value: number | null | undefined): void {
    this.element.value = value == null ? '' : formatNumber(value, 0);
  }

  registerOnChange(fn: (value: number | null) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.element.disabled = isDisabled;
  }

  protected handleInput(): void {
    const raw = this.element.value;
    const caret = this.element.selectionStart ?? raw.length;
    // Số chữ số đứng TRƯỚC con trỏ — để đặt lại đúng chỗ sau khi thêm/bớt dấu chấm.
    const digitsBeforeCaret = raw.slice(0, caret).replace(/\D/g, '').length;
    const digits = raw.replace(/\D/g, '').slice(0, this.maxDigits());
    const value = digits ? Number(digits) : null;
    const formatted = value == null ? '' : formatNumber(value, 0);
    if (raw !== formatted) {
      this.element.value = formatted;
      this.restoreCaret(formatted, Math.min(digitsBeforeCaret, digits.length));
    }
    this.onChange(value);
  }

  private restoreCaret(formatted: string, digitsBefore: number): void {
    if (document.activeElement !== this.element) {
      return;
    }
    let seen = 0;
    let position = 0;
    while (position < formatted.length && seen < digitsBefore) {
      if (/\d/.test(formatted[position])) {
        seen += 1;
      }
      position += 1;
    }
    this.element.setSelectionRange(position, position);
  }
}
