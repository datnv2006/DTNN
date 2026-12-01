import {
  API_DATE,
  API_DATETIME,
  DISPLAY_DATE,
  DISPLAY_DATETIME,
  formatDate,
  fromApiDate,
  fromApiDateTime,
  toApiDate,
  toApiDateEndOfDay,
  toApiDateTime,
} from './format-date';

/**
 * Rule/frontend-angular.md §13: util format ngày là chỗ dễ sai nhất và rẻ nhất để test.
 *
 * §11.2 (sửa 2026-08-27): API dùng `yyyy-MM-dd` / RFC 3339 theo chuẩn liên danh; hiển thị vẫn
 * `dd/MM/yyyy`. Lẫn hai bộ này là lỗi im lặng — người dùng thấy `2026-08-27`, hoặc backend nhận
 * chuỗi không parse được và trả 400 mà không rõ vì sao.
 */
describe('format-date', () => {
  it('tách bạch định dạng API và định dạng hiển thị', () => {
    expect(API_DATE).toBe('YYYY-MM-DD');
    expect(API_DATETIME).toBe('YYYY-MM-DDTHH:mm:ssZ');
    expect(DISPLAY_DATE).toBe('DD/MM/YYYY');
    expect(DISPLAY_DATETIME).toBe('DD/MM/YYYY HH:mm:ss');
  });

  describe('toApiDate', () => {
    it('đổi Date sang chuỗi yyyy-MM-dd', () => {
      expect(toApiDate(new Date(2026, 7, 22))).toBe('2026-08-22');
    });

    it('null/undefined trả null chứ không phải chuỗi rỗng', () => {
      expect(toApiDate(null)).toBeNull();
      expect(toApiDate(undefined)).toBeNull();
    });
  });

  describe('toApiDateTime', () => {
    it('ra RFC 3339 có offset', () => {
      const out = toApiDateTime(new Date(2026, 7, 22, 9, 5, 3));
      expect(out).toMatch(/^2026-08-22T09:05:03[+-]\d{2}:\d{2}$/);
    });

    it('offset phải có dấu hai chấm — +0700 là sai chuẩn RFC 3339', () => {
      expect(toApiDateTime(new Date(2026, 7, 22))).not.toMatch(/[+-]\d{4}$/);
    });
  });

  describe('fromApiDate', () => {
    it('parse chuỗi yyyy-MM-dd của backend', () => {
      const parsed = fromApiDate('2026-08-22');
      expect(parsed?.getFullYear()).toBe(2026);
      expect(parsed?.getMonth()).toBe(7);
      expect(parsed?.getDate()).toBe(22);
    });

    it('parse chuỗi RFC 3339 có offset', () => {
      expect(fromApiDate('2026-08-22T13:45:01+07:00')?.getDate()).toBe(22);
    });

    it('vẫn nhận dd/MM/yyyy — dữ liệu cũ và API bên thứ ba chưa đổi', () => {
      expect(fromApiDate('22/08/2026')?.getMonth()).toBe(7);
    });

    it('ngày không tồn tại trả null thay vì trôi sang tháng sau', () => {
      expect(fromApiDate('2026-02-31')).toBeNull();
    });

    it('chuỗi rỗng / null / rác trả null', () => {
      expect(fromApiDate('')).toBeNull();
      expect(fromApiDate(null)).toBeNull();
      expect(fromApiDate('khong-phai-ngay')).toBeNull();
    });
  });

  describe('fromApiDateTime', () => {
    it('nhận cả chuỗi có giờ lẫn chuỗi chỉ có ngày', () => {
      expect(fromApiDateTime('2026-08-22T13:45:01+07:00')?.getHours()).toBe(13);
      expect(fromApiDateTime('2026-08-22')?.getDate()).toBe(22);
    });
  });

  describe('formatDate', () => {
    it('chuỗi backend RFC 3339 → hiển thị dd/MM/yyyy', () => {
      expect(formatDate('2026-08-22T10:30:00+07:00')).toBe('22/08/2026');
      expect(formatDate('2026-08-22T10:30:00+07:00', true)).toBe('22/08/2026 10:30:00');
    });

    it('chuỗi backend chỉ có ngày', () => {
      expect(formatDate('2026-08-22')).toBe('22/08/2026');
    });

    it('KHÔNG bao giờ trả về định dạng API', () => {
      expect(formatDate('2026-08-22')).not.toBe('2026-08-22');
    });

    it('giá trị rỗng / rác trả chuỗi rỗng, không ném lỗi', () => {
      expect(formatDate(null)).toBe('');
      expect(formatDate('khong-phai-ngay')).toBe('');
    });
  });

  describe('toApiDateEndOfDay', () => {
    it('lấy cuối ngày để lọc "đến ngày" không mất dữ liệu ngày cuối', () => {
      expect(toApiDateEndOfDay(new Date(2026, 7, 22))).toMatch(/^2026-08-22T23:59:59[+-]\d{2}:\d{2}$/);
    });

    it('không có ngày thì trả null', () => {
      expect(toApiDateEndOfDay(null)).toBeNull();
    });
  });
});
