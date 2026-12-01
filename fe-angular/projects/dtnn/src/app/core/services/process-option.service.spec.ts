import { TestBed } from '@angular/core/testing';
import { GoodsCategoryService } from '@features/category/goods-category/services/goods-category.service';
import { of, throwError } from 'rxjs';
import { apiDtnn } from '../api.dtnn.const';
import { AppHttpApiService } from '../http-api.service';
import { ProcessOptionService } from './process-option.service';

type Row = { id: number; code: string; name?: string; value?: string; description?: string };

describe('ProcessOptionService (AP_DOMAIN theo mã menu)', () => {
  let service: ProcessOptionService;
  let get: jasmine.Spy;

  const setup = (response: (params: { type: string }) => unknown): void => {
    get = jasmine.createSpy('get').and.callFake((_a: unknown, _b: unknown, opts: { type: string }) => response(opts));
    TestBed.configureTestingModule({
      providers: [
        { provide: AppHttpApiService, useValue: { get } },
        { provide: GoodsCategoryService, useValue: {} },
      ],
    });
    service = TestBed.inject(ProcessOptionService);
  };
  const typeOfCall = (i: number): string => get.calls.argsFor(i)[2].type;

  describe('moduleDirection', () => {
    const rows: Row[] = [
      { id: 1, code: 'NHAP_HANG', name: 'Nhập hàng', value: 'IMPORT' },
      { id: 2, code: 'XUAT_HANG', name: 'Xuất hàng', value: ' export ' },
      { id: 3, code: 'CHAT_LUONG', name: 'Chất lượng', value: '' },
      { id: 4, code: 'LA', name: 'Lạ', value: 'KHAC' },
    ];

    it('đọc VALUE của TYPE MODULE_CODE theo CODE, không phân biệt hoa thường/khoảng trắng', () => {
      setup(() => of(rows));
      const got: unknown[] = [];
      service.moduleDirection('NHAP_HANG').subscribe((d) => got.push(d));
      service.moduleDirection('xuat_hang').subscribe((d) => got.push(d));
      expect(got).toEqual(['IMPORT', 'EXPORT']);
      expect(get.calls.mostRecent().args[1]).toBe(apiDtnn.apDomain.byTypeActive);
      expect(typeOfCall(0)).toBe('MODULE_CODE');
      expect(get).toHaveBeenCalledTimes(1); // cùng TYPE ⇒ dùng chung 1 lần gọi
    });

    it('phân hệ không phải nhập/xuất, VALUE lạ, mã không khai hoặc rỗng ⇒ null', () => {
      setup(() => of(rows));
      const got: unknown[] = [];
      for (const code of ['CHAT_LUONG', 'LA', 'KHONG_CO', '', null, undefined]) {
        service.moduleDirection(code).subscribe((d) => got.push(d));
      }
      expect(got).toEqual([null, null, null, null, null, null]);
    });
  });

  describe('goodsGroups', () => {
    it('TYPE = {MENU}_CATEGORY_CODE; VALUE tách phẩy, bỏ khoảng trắng và phần rỗng; xếp theo id', () => {
      setup(() =>
        of([
          { id: 30, code: 'VT', name: 'Vật tư', value: 'VT-CHCN, VT-DVCN ,' },
          { id: 10, code: 'LT', name: 'Lương thực', value: 'LT' },
          { id: 20, code: 'MUOI', value: undefined },
        ] as Row[]),
      );
      let groups: unknown[] = [];
      service.goodsGroups('MENU_X').subscribe((g) => (groups = g));
      expect(typeOfCall(0)).toBe('MENU_X_CATEGORY_CODE');
      expect(groups).toEqual([
        { id: 10, value: 'LT', label: 'Lương thực', categoryCodes: ['LT'] },
        { id: 20, value: 'MUOI', label: 'MUOI', categoryCodes: [] },
        { id: 30, value: 'VT', label: 'Vật tư', categoryCodes: ['VT-CHCN', 'VT-DVCN'] },
      ]);
    });

    it('chưa khai TYPE ⇒ [] (màn ẩn ô); thiếu mã menu ⇒ [] và không gọi HTTP', () => {
      setup(() => of([]));
      let got: unknown[] = ['x'];
      service.goodsGroups('MENU_Y').subscribe((g) => (got = g));
      expect(got).toEqual([]);
      got = ['x'];
      service.goodsGroups(null).subscribe((g) => (got = g));
      expect(got).toEqual([]);
      expect(get).toHaveBeenCalledTimes(1);
    });
  });

  describe('methodOptions', () => {
    it('TYPE = {MENU}_METHOD_{NHÓM}; hint = DESCRIPTION đã trim, rỗng thì không có hint', () => {
      setup(() =>
        of([
          { id: 2, code: 'B', name: 'Hình thức B', description: '  (a, b)  ' },
          { id: 1, code: 'A', name: 'Hình thức A', description: ' ' },
        ] as Row[]),
      );
      let opts: unknown[] = [];
      service.methodOptions('MENU_X', 'VT').subscribe((o) => (opts = o));
      expect(typeOfCall(0)).toBe('MENU_X_METHOD_VT');
      expect(opts).toEqual([
        { id: 1, value: 'A', label: 'Hình thức A' },
        { id: 2, value: 'B', label: 'Hình thức B', hint: '(a, b)' },
      ]);
    });

    it('thiếu mã menu hoặc mã nhóm ⇒ [] và không gọi HTTP', () => {
      setup(() => of([]));
      const got: unknown[][] = [];
      service.methodOptions('MENU_X', null).subscribe((o) => got.push(o));
      service.methodOptions(null, 'LT').subscribe((o) => got.push(o));
      expect(got).toEqual([[], []]);
      expect(get).not.toHaveBeenCalled();
    });

    it('cache theo TYPE: gọi lại không gọi HTTP, nhóm khác là TYPE khác', () => {
      setup(() => of([{ id: 1, code: 'A', name: 'A' }]));
      service.methodOptions('M', 'LT').subscribe();
      service.methodOptions('M', 'LT').subscribe();
      expect(get).toHaveBeenCalledTimes(1);
      service.methodOptions('M', 'VT').subscribe();
      expect(get).toHaveBeenCalledTimes(2);
      expect(typeOfCall(1)).toBe('M_METHOD_VT');
    });

    it('lỗi thì trả [] và KHÔNG cache để lần sau gọi lại', () => {
      let fail = true;
      setup(() => (fail ? throwError(() => new Error('boom')) : of([{ id: 1, code: 'A', name: 'A' }])));
      let first: unknown[] = [{}];
      service.methodOptions('M', 'LT').subscribe((r) => (first = r));
      expect(first).toEqual([]);

      fail = false;
      let second: unknown[] = [];
      service.methodOptions('M', 'LT').subscribe((r) => (second = r));
      expect(second).toHaveSize(1);
      expect(get).toHaveBeenCalledTimes(2);
    });
  });
});
