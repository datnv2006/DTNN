import { FilterService } from 'primeng/api';
import { setupVietnameseFilter, stripVietnameseAccents } from './vietnamese-filter.util';

describe('vietnamese-filter.util', () => {
  describe('stripVietnameseAccents', () => {
    it('bỏ dấu tiếng Việt hoa và thường', () => {
      expect(stripVietnameseAccents('Lương thực')).toBe('luong thuc');
      expect(stripVietnameseAccents('Vật tư - Thiết bị')).toBe('vat tu - thiet bi');
      expect(stripVietnameseAccents('Đường kính trắng')).toBe('duong kinh trang');
      expect(stripVietnameseAccents('Thóc')).toBe('thoc');
      expect(stripVietnameseAccents('Gạo tẻ')).toBe('gao te');
      expect(stripVietnameseAccents('Muối')).toBe('muoi');
    });

    it('xử lý chuỗi rỗng và null/undefined', () => {
      expect(stripVietnameseAccents('')).toBe('');
      expect(stripVietnameseAccents(null)).toBe('');
      expect(stripVietnameseAccents(undefined)).toBe('');
    });
  });

  describe('setupVietnameseFilter', () => {
    let filterService: FilterService;

    beforeEach(() => {
      filterService = new FilterService();
      setupVietnameseFilter(filterService);
    });

    it('contains: tìm kiếm không dấu khớp nhãn có dấu', () => {
      const match1 = filterService.filters['contains']('Lương thực', 'luong');
      expect(match1).toBeTrue();

      const match2 = filterService.filters['contains']('Lương thực', 'thuc');
      expect(match2).toBeTrue();

      const match3 = filterService.filters['contains']('Thóc', 'thoc');
      expect(match3).toBeTrue();

      const match4 = filterService.filters['contains']('Đường kính trắng', 'duong');
      expect(match4).toBeTrue();

      const noMatch = filterService.filters['contains']('Lương thực', 'gao');
      expect(noMatch).toBeFalse();
    });

    it('contains: tìm kiếm có dấu khớp nhãn có dấu', () => {
      const match1 = filterService.filters['contains']('Lương thực', 'Lương');
      expect(match1).toBeTrue();

      const match2 = filterService.filters['contains']('Gạo tẻ', 'gạo');
      expect(match2).toBeTrue();
    });

    it('contains: xử lý filter rỗng', () => {
      expect(filterService.filters['contains']('Thóc', '')).toBeTrue();
      expect(filterService.filters['contains']('Thóc', '  ')).toBeTrue();
      expect(filterService.filters['contains']('Thóc', null)).toBeTrue();
      expect(filterService.filters['contains']('Thóc', undefined)).toBeTrue();
    });

    it('startsWith & endsWith & equals', () => {
      expect(filterService.filters['startsWith']('Đường kính trắng', 'duong')).toBeTrue();
      expect(filterService.filters['startsWith']('Đường kính trắng', 'kinh')).toBeFalse();

      expect(filterService.filters['endsWith']('Đường kính trắng', 'trang')).toBeTrue();
      expect(filterService.filters['endsWith']('Đường kính trắng', 'duong')).toBeFalse();

      expect(filterService.filters['equals']('Thóc', 'thoc')).toBeTrue();
      expect(filterService.filters['equals']('Thóc', 'Gạo')).toBeFalse();
    });
  });
});
