import { HttpErrorResponse } from '@angular/common/http';
import { FormGroup } from '@angular/forms';

/**
 * Ô NHẬP nhận con trỏ — `[role="combobox"]` là ô chọn của PrimeNG (`p-select` dựng `<span>` chứ
 * không dựng `<input>`).
 */
const INPUT_SELECTOR = 'input:not([type="hidden"]), textarea, select, [role="combobox"]';

/**
 * Lối lui khi thẻ bọc không có ô nhập (vd `cmm-button`). `[tabindex]` loại `-1` vì đó là phần tử
 * cố ý đứng ngoài thứ tự TAB.
 *
 * ⚠️ Phải tách 2 lượt chứ không gộp một selector: `querySelector` trả phần tử đầu tiên theo thứ tự
 * DOM, mà trong `cmm-search-input` nút ×/kính lúp đứng TRƯỚC ô nhập ⇒ gộp là con trỏ rơi vào nút
 * (đo E2E 20/10).
 */
const FALLBACK_SELECTOR = 'button, [tabindex]:not([tabindex="-1"])';

/**
 * Lỗi "đã tồn tại" của backend — câu trong `messages_vi.properties` / `messages.properties`
 * (vd `apDomain.validation.duplicate`, `goodsAttribute.validation.code.duplicate`).
 *
 * Cố ý KHÔNG bắt chữ "trùng": `goodsAttribute.validation.valueCode.duplicate` ("Mã giá trị bị trùng
 * lặp") là lỗi của LƯỚI giá trị, không phải ô Mã — bắt nhầm là đưa con trỏ sai chỗ.
 */
const ALREADY_EXISTS_PATTERN = /đã tồn tại|already exists?/i;

/**
 * Đưa con trỏ vào `el` — hoặc phần tử focus được đầu tiên bên trong nó, khi `el` là thẻ bọc
 * (`cmm-select`, `cmm-search-input`…). Trả `true` nếu con trỏ đã thật sự nằm ở đó.
 */
export function focusElement(el: Element | null | undefined): boolean {
  if (!(el instanceof HTMLElement)) {
    return false;
  }
  const target = [INPUT_SELECTOR, FALLBACK_SELECTOR]
    .map((selector) => (el.matches(selector) ? el : el.querySelector<HTMLElement>(selector)))
    .find((found): found is HTMLElement => !!found);
  if (!target || (target as HTMLInputElement).disabled) {
    return false;
  }
  // `focus()` tự cuộn phần tử vào tầm nhìn — không cần `scrollIntoView()`.
  target.focus();
  return document.activeElement === target;
}

/** Đưa con trỏ vào ô của control `controlName` (tra theo thuộc tính `formcontrolname` trong `host`). */
export function focusFormControl(host: HTMLElement, controlName: string): boolean {
  return focusElement(host.querySelector(`[formcontrolname="${controlName}"]`));
}

/**
 * Quy định chung #34 — sau khi báo lỗi, con trỏ về trường lỗi ĐẦU TIÊN.
 *
 * Duyệt **control theo thứ tự khai** trong `fb.group()` (trùng thứ tự hiển thị trên form) rồi mới
 * tra ngược ra DOM. KHÔNG quét DOM bằng `.ng-invalid`: thẻ `<form [formGroup]>` cũng mang
 * `.ng-invalid` khi form hỏng ⇒ selector kiểu `.ng-invalid input` khớp MỌI ô, luôn trả ô trên cùng.
 *
 * Control `disabled` có `status = DISABLED` nên `.invalid` luôn `false` — tự bị bỏ qua.
 */
export function focusFirstInvalidControl(form: FormGroup, host: HTMLElement): boolean {
  const name = Object.keys(form.controls).find((key) => form.controls[key].invalid);
  return name ? focusFormControl(host, name) : false;
}

/** `true` khi backend từ chối lưu vì bản ghi cùng khoá đã tồn tại (trùng mã). */
export function isAlreadyExistsError(error: unknown): boolean {
  if (!(error instanceof HttpErrorResponse)) {
    return false;
  }
  const body = error.error as { message?: unknown; detail?: unknown } | null;
  return [body?.message, body?.detail].some(
    (text) => typeof text === 'string' && ALREADY_EXISTS_PATTERN.test(text.normalize('NFC')),
  );
}
