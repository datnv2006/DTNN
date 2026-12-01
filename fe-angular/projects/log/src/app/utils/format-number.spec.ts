import { DEFAULT_FRACTION_DIGITS, formatNumber, parseNumber, PRECISION, roundHalfUp } from './format-number';

/**
 * Rule/frontend-angular.md §11.3: 2 số lẻ mặc định, làm tròn **half-up** khớp
 * `BigDecimal.HALF_UP` của backend, hiển thị `1.234.567,89`, API nhận số thô.
 */
describe('format-number', () => {
  it('mặc định 2 chữ số thập phân', () => {
    expect(DEFAULT_FRACTION_DIGITS).toBe(2);
  });

  it('4 nhóm ngoại lệ giữ đúng độ chính xác đã chốt', () => {
    expect(PRECISION.QUALITY).toBe(4);
    expect(PRECISION.LOSS_RATE).toBe(4);
    expect(PRECISION.GPS).toBe(6);
    expect(PRECISION.DYNAMIC_ATTRIBUTE).toBe(4);
  });

  describe('roundHalfUp', () => {
    it('0,5 làm tròn LÊN (khác Math.round với số âm)', () => {
      expect(roundHalfUp(1.005)).toBe(1.01);
      expect(roundHalfUp(2.345)).toBe(2.35);
    });

    it('số âm làm tròn ra xa 0, đối xứng với số dương', () => {
      expect(roundHalfUp(-1.005)).toBe(-1.01);
      expect(roundHalfUp(-2.345)).toBe(-2.35);
    });

    it('không dính sai số dấu phẩy động của JS', () => {
      // 0.1 + 0.2 = 0.30000000000000004 nếu cộng thẳng.
      expect(roundHalfUp(0.1 + 0.2)).toBe(0.3);
    });

    it('theo được độ chính xác cao của nhóm ngoại lệ', () => {
      expect(roundHalfUp(10.123456789, PRECISION.GPS)).toBe(10.123457);
    });

    it('giá trị không hữu hạn trả 0 thay vì NaN', () => {
      expect(roundHalfUp(Number.NaN)).toBe(0);
      expect(roundHalfUp(Number.POSITIVE_INFINITY)).toBe(0);
    });
  });

  describe('formatNumber', () => {
    it('phân cách nghìn bằng dấu chấm, thập phân bằng dấu phẩy', () => {
      expect(formatNumber(1234567.89)).toBe('1.234.567,89');
    });

    it('phần thập phân bằng 0 thì không hiện', () => {
      expect(formatNumber(1000)).toBe('1.000');
    });

    it('số âm giữ dấu trừ đằng trước', () => {
      expect(formatNumber(-1234.5)).toBe('-1.234,5');
    });

    it('rỗng / null / rác trả chuỗi rỗng', () => {
      expect(formatNumber(null)).toBe('');
      expect(formatNumber('')).toBe('');
      expect(formatNumber('abc')).toBe('');
    });
  });

  describe('parseNumber', () => {
    it('bóc chuỗi hiển thị về số thô để gửi API', () => {
      expect(parseNumber('1.234.567,89')).toBe(1234567.89);
    });

    it('nhận luôn kiểu number', () => {
      expect(parseNumber(12.5)).toBe(12.5);
    });

    it('rỗng / rác trả null để bên gọi tự quyết', () => {
      expect(parseNumber('')).toBeNull();
      expect(parseNumber(null)).toBeNull();
      expect(parseNumber('abc')).toBeNull();
    });
  });
});
