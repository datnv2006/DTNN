import { TestBed } from '@angular/core/testing';
import { FormControl, Validators } from '@angular/forms';
import { provideValidationMessages, ValidationService } from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import en from '../../../public/translate/en.json';
import vi from '../../../public/translate/vi.json';

/**
 * Câu lỗi độ dài DÙNG CHUNG (VALIDATION.maxlength/minlength) — màn nào không truyền `customMessages`
 * thì `cmmValidation` hiện câu này. Trước 28/10 cả hai ghi câu của form mật khẩu
 * ("Mật khẩu không hợp lệ…", "Tối thiểu 8 ký tự, Tối đa 30 ký tự") cho MỌI ô.
 */
describe('VALIDATION.maxlength / minlength dùng chung', () => {
  let validation: ValidationService;
  let translate: TranslateService;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()], providers: [provideValidationMessages()] });
    translate = TestBed.inject(TranslateService);
    translate.setTranslation('vi', vi);
    translate.setTranslation('en', en);
    translate.use('vi');
    validation = TestBed.inject(ValidationService);
  });

  const messageOf = (control: FormControl, field: string): string => {
    control.markAsTouched();
    return validation.getErrorMessage(control, field);
  };

  it('vượt độ dài: nêu tên trường + số ký tự tối đa, không nhắc mật khẩu', () => {
    const control = new FormControl('a'.repeat(51), Validators.maxLength(50));
    expect(messageOf(control, 'Mã PIN')).toBe('Mã PIN không được vượt quá 50 ký tự.');
  });

  it('thiếu độ dài: nêu tên trường + số ký tự tối thiểu', () => {
    const control = new FormControl('ab', Validators.minLength(3));
    expect(messageOf(control, 'Mã kho')).toBe('Mã kho phải có ít nhất 3 ký tự.');
  });

  it('tiếng Anh cũng đúng tham số', () => {
    translate.use('en');
    expect(messageOf(new FormControl('abcdef', Validators.maxLength(5)), 'Code')).toBe('Code must not exceed 5 characters.');
    expect(messageOf(new FormControl('ab', Validators.minLength(3)), 'Code')).toBe('Code must be at least 3 characters.');
  });
});
