import { HttpErrorResponse } from '@angular/common/http';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { focusElement, focusFirstInvalidControl, focusFormControl, isAlreadyExistsError } from './focus-form-field';

describe('focus-form-field', () => {
  let host: HTMLElement;

  /** Gắn vào `document.body` — phần tử ngoài tài liệu thì `focus()` không ăn. */
  const dung = (html: string) => {
    host = document.createElement('div');
    host.innerHTML = html;
    document.body.appendChild(host);
  };

  afterEach(() => host?.remove());

  describe('focusElement', () => {
    // DOM thật của cmm-search-input: nút đứng TRƯỚC ô nhập — gộp 1 selector là con trỏ rơi vào nút (E2E 20/10).
    it('thẻ bọc (cmm-search-input) -> ô nhập bên trong, KHÔNG phải nút đứng trước nó', () => {
      dung('<cmm-search-input><button id="x">×</button><input id="q" /></cmm-search-input>');

      expect(focusElement(host.querySelector('cmm-search-input'))).toBeTrue();
      expect(document.activeElement?.id).toBe('q');
    });

    it('thẻ bọc không có ô nhập (cmm-button) -> lùi về nút', () => {
      dung('<cmm-button><button id="b">+</button></cmm-button>');

      expect(focusElement(host.querySelector('cmm-button'))).toBeTrue();
      expect(document.activeElement?.id).toBe('b');
    });

    it('ô chọn PrimeNG dựng <span role="combobox"> -> focus span đó', () => {
      dung('<cmm-select><span id="cb" role="combobox" tabindex="0"></span></cmm-select>');

      expect(focusElement(host.querySelector('cmm-select'))).toBeTrue();
      expect(document.activeElement?.id).toBe('cb');
    });

    it('ô disabled hoặc không có phần tử -> false, không đụng con trỏ', () => {
      dung('<input id="a" disabled />');

      expect(focusElement(host.querySelector('#a'))).toBeFalse();
      expect(focusElement(null)).toBeFalse();
    });
  });

  describe('focusFirstInvalidControl', () => {
    const form = () =>
      new FormGroup({
        code: new FormControl({ value: '', disabled: true }, Validators.required),
        name: new FormControl('N', Validators.required),
        value: new FormControl('', Validators.required),
      });

    // <form> cũng mang .ng-invalid khi form hỏng — quét DOM theo class sẽ luôn trúng ô trên cùng.
    it('theo thứ tự control, bỏ qua ô disabled và ô hợp lệ -> ô lỗi đầu tiên', () => {
      dung(
        '<form class="ng-invalid"><input formcontrolname="code" disabled /><input formcontrolname="name" />' +
          '<input id="v" formcontrolname="value" /></form>',
      );

      expect(focusFirstInvalidControl(form(), host)).toBeTrue();
      expect(document.activeElement?.id).toBe('v');
    });

    it('form hợp lệ -> false', () => {
      dung('<input formcontrolname="name" />');
      const valid = new FormGroup({ name: new FormControl('N', Validators.required) });

      expect(focusFirstInvalidControl(valid, host)).toBeFalse();
    });
  });

  it('focusFormControl tra theo thuộc tính formcontrolname', () => {
    dung('<input id="t" formcontrolname="type" />');

    expect(focusFormControl(host, 'type')).toBeTrue();
    expect(document.activeElement?.id).toBe('t');
  });

  describe('isAlreadyExistsError', () => {
    const loi = (body: unknown) => new HttpErrorResponse({ status: 400, error: body });

    it('câu "đã tồn tại" (vi) hoặc "already exists" (en) ở message/detail -> true', () => {
      expect(isAlreadyExistsError(loi({ detail: 'Loại danh mục T và Mã danh mục C đã tồn tại' }))).toBeTrue();
      expect(isAlreadyExistsError(loi({ message: 'Goods attribute with code X already exists' }))).toBeTrue();
    });

    it('lỗi "trùng lặp" của lưới giá trị, lỗi khác, hay không phải HttpErrorResponse -> false', () => {
      expect(isAlreadyExistsError(loi({ detail: 'Mã giá trị bị trùng lặp: A' }))).toBeFalse();
      expect(isAlreadyExistsError(loi({ detail: 'Hệ thống bận' }))).toBeFalse();
      expect(isAlreadyExistsError(loi(null))).toBeFalse();
      expect(isAlreadyExistsError(new Error('đã tồn tại'))).toBeFalse();
    });
  });
});
