import { FormControl } from '@angular/forms';
import { notBlank } from './not-blank';

describe('notBlank', () => {
  it('chuỗi chỉ có khoảng trắng hoặc rỗng bị coi là chưa nhập (lỗi required)', () => {
    expect(notBlank(new FormControl('   '))).toEqual({ required: true });
    expect(notBlank(new FormControl(' \t\n '))).toEqual({ required: true });
    expect(notBlank(new FormControl(''))).toEqual({ required: true });
  });

  it('có ký tự thật thì hợp lệ, kể cả khi có khoảng trắng hai đầu', () => {
    expect(notBlank(new FormControl('CT-DO-AM'))).toBeNull();
    expect(notBlank(new FormControl('  Độ ẩm  '))).toBeNull();
  });

  it('null hoặc không phải chuỗi thì để Validators.required lo', () => {
    expect(notBlank(new FormControl(null))).toBeNull();
    expect(notBlank(new FormControl(5))).toBeNull();
  });
});
