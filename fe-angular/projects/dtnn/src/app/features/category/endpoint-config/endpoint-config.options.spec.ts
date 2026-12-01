import { TestBed } from '@angular/core/testing';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { translatedOptions } from './endpoint-config.options';

/**
 * Lỗi tester báo: ô lọc "Loại điểm kết nối" / "Trạng thái" hiện nguyên mã
 * `endpointConfig.type.internalLookup`… vì nhãn dịch bằng `translate.instant()` MỘT lần lúc tạo
 * đối tượng — khi file ngôn ngữ chưa tải xong thì `instant` trả về chính cái key và bị đóng băng.
 */
describe('translatedOptions', () => {
  const OPTIONS = [
    { value: 'A', label: 'demo.type.a' },
    { value: 'B', label: 'demo.type.b' },
  ];

  let translate: TranslateService;

  const create = () =>
    TestBed.runInInjectionContext(() => translatedOptions(translate, OPTIONS));

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()] });
    translate = TestBed.inject(TranslateService);
  });

  it('giữ nguyên value, đổi label theo bản dịch', () => {
    translate.setTranslation('vi', { demo: { type: { a: 'Nhãn A', b: 'Nhãn B' } } });
    translate.use('vi');

    const options = create();

    expect(options()).toEqual([
      { value: 'A', label: 'Nhãn A' },
      { value: 'B', label: 'Nhãn B' },
    ]);
  });

  it('CA CỦA TESTER: bản dịch nạp xong SAU lúc tạo thì nhãn tự cập nhật, không kẹt ở mã', () => {
    const options = create();
    expect(options().map((o) => o.label)).toEqual(['demo.type.a', 'demo.type.b']);

    translate.setTranslation('vi', { demo: { type: { a: 'Nhãn A', b: 'Nhãn B' } } });
    translate.use('vi');

    expect(options().map((o) => o.label)).toEqual(['Nhãn A', 'Nhãn B']);
  });

  it('đổi ngôn ngữ thì nhãn đổi theo', () => {
    translate.setTranslation('vi', { demo: { type: { a: 'Nhãn A', b: 'Nhãn B' } } });
    translate.setTranslation('en', { demo: { type: { a: 'Label A', b: 'Label B' } } });
    translate.use('vi');
    const options = create();

    translate.use('en');

    expect(options().map((o) => o.label)).toEqual(['Label A', 'Label B']);
  });

  it('nhãn không phải key (vd "Basic") thì giữ nguyên chữ', () => {
    const plain = TestBed.runInInjectionContext(() =>
      translatedOptions(translate, [{ value: 'BASIC', label: 'Basic' }]),
    );

    expect(plain()[0].label).toBe('Basic');
  });
});
