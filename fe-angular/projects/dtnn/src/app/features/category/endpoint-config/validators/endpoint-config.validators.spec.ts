import { FormControl } from '@angular/forms';
import { maxBytes, notBlank } from './endpoint-config.validators';

describe('notBlank', () => {
  it('chuỗi toàn dấu cách (kể cả tab/xuống dòng) là thiếu — Validators.required cho qua chuỗi này', () => {
    expect(notBlank(new FormControl('   '))).toEqual({ required: true });
    expect(notBlank(new FormControl(' \t\n '))).toEqual({ required: true });
    expect(notBlank(new FormControl(''))).toEqual({ required: true });
  });

  it('có chữ thì qua, kể cả có dấu cách hai đầu', () => {
    expect(notBlank(new FormControl('API_X'))).toBeNull();
    expect(notBlank(new FormControl('  API_X  '))).toBeNull();
  });

  it('giá trị không phải chuỗi (null, số) để Validators.required lo', () => {
    expect(notBlank(new FormControl(null))).toBeNull();
    expect(notBlank(new FormControl(5))).toBeNull();
  });
});

/**
 * Cột Oracle khai `VARCHAR2(n)` không kèm CHAR nên giới hạn tính theo BYTE (đo trên DB DEV).
 * Chữ có dấu tiếng Việt chiếm 2–3 byte, nên đếm `value.length` là vẫn vỡ ORA-12899.
 * Dùng khóa lỗi `maxlength` chuẩn để `customMessages.maxlength` của cmmValidation hiểu.
 */
describe('maxBytes', () => {
  it('đúng giới hạn thì qua, vượt 1 byte thì lỗi maxlength kèm số byte thực', () => {
    expect(maxBytes(3)(new FormControl('abc'))).toBeNull();
    expect(maxBytes(3)(new FormControl('abcd'))).toEqual({ maxlength: { requiredLength: 3, actualLength: 4 } });
  });

  it('đếm byte UTF-8 chứ không đếm ký tự: "ệ" = 3 byte', () => {
    expect(maxBytes(3)(new FormControl('ệ'))).toBeNull();
    // 2 ký tự nhưng 4 byte
    expect(maxBytes(3)(new FormControl('ệa'))).toEqual({ maxlength: { requiredLength: 3, actualLength: 4 } });
  });

  it('khớp ca của tester: 101 ký tự ASCII vượt CODE VARCHAR2(100)', () => {
    expect(maxBytes(100)(new FormControl('A'.repeat(100)))).toBeNull();
    expect(maxBytes(100)(new FormControl('A'.repeat(101)))).not.toBeNull();
  });

  it('trống hoặc không phải chuỗi thì bỏ qua', () => {
    expect(maxBytes(3)(new FormControl(''))).toBeNull();
    expect(maxBytes(3)(new FormControl(null))).toBeNull();
    expect(maxBytes(3)(new FormControl(123456))).toBeNull();
  });
});
