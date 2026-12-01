import { FormControl, Validators } from '@angular/forms';
import {
  POSITIVE_QTY_ERROR,
  blockNegativeQtyKey,
  normalizeQtyKeyword,
  positiveQtyValidator,
} from './preservation-qty.util';

describe('positiveQtyValidator — Số lượng bìa sổ phải > 0', () => {
  const errorsOf = (value: unknown) => positiveQtyValidator(new FormControl(value));

  it('số âm (vd -50, -0,001) bị chặn — lỗi tester 16/10: lưu và phê duyệt được sổ số lượng -50', () => {
    expect(errorsOf(-50)).toEqual({ [POSITIVE_QTY_ERROR]: true });
    expect(errorsOf(-0.001)).toEqual({ [POSITIVE_QTY_ERROR]: true });
  });

  it('0 cũng bị chặn — "lớn hơn 0", không phải "không âm"', () => {
    expect(errorsOf(0)).toEqual({ [POSITIVE_QTY_ERROR]: true });
    expect(errorsOf('0')).toEqual({ [POSITIVE_QTY_ERROR]: true });
  });

  it('số dương, kể cả số thập phân rất nhỏ hoặc nhập dạng chuỗi, hợp lệ', () => {
    expect(errorsOf(0.001)).toBeNull();
    expect(errorsOf(50)).toBeNull();
    expect(errorsOf(12.5)).toBeNull();
    expect(errorsOf('12.5')).toBeNull();
  });

  it('không phải số thì chặn', () => {
    expect(errorsOf('abc')).toEqual({ [POSITIVE_QTY_ERROR]: true });
    expect(errorsOf(Number.NaN)).toEqual({ [POSITIVE_QTY_ERROR]: true });
  });

  it('ô trống: validator này im lặng, để `required` báo thiếu — đúng một lỗi cho một ô', () => {
    for (const empty of [null, undefined, '']) {
      const control = new FormControl(empty, [Validators.required, positiveQtyValidator]);

      expect(positiveQtyValidator(control)).toBeNull();
      expect(control.errors).toEqual({ required: true });
    }
  });

  it('ghép với required: -50 chỉ còn lỗi "positive" (thông báo "Số lượng phải lớn hơn 0")', () => {
    const control = new FormControl(-50, [Validators.required, positiveQtyValidator]);

    expect(control.errors).toEqual({ [POSITIVE_QTY_ERROR]: true });
  });
});

describe('blockNegativeQtyKey — không cho gõ dấu âm vào ô Số lượng (tester 21/10)', () => {
  const press = (key: string) => {
    const event = new KeyboardEvent('keydown', { key, cancelable: true });
    return { blocked: blockNegativeQtyKey(event), prevented: event.defaultPrevented };
  };

  it('chặn "-", "+", "e", "E"', () => {
    for (const key of ['-', '+', 'e', 'E']) {
      expect(press(key)).toEqual({ blocked: true, prevented: true });
    }
  });

  it('chữ số, dấu thập phân và phím điều hướng vẫn gõ được', () => {
    for (const key of ['1', '0', '.', ',', 'Backspace', 'ArrowUp', 'ArrowDown', 'Tab']) {
      expect(press(key)).toEqual({ blocked: false, prevented: false });
    }
  });
});

describe('normalizeQtyKeyword — ô lọc "Số lượng" là MỘT ô chữ, khớp chứa (md dòng 22)', () => {
  it('trống / chỉ khoảng trắng / null → rỗng (không lọc)', () => {
    expect(normalizeQtyKeyword('')).toBe('');
    expect(normalizeQtyKeyword('   ')).toBe('');
    expect(normalizeQtyKeyword(null)).toBe('');
    expect(normalizeQtyKeyword(undefined)).toBe('');
  });

  it('chuỗi số trơn giữ nguyên (khớp chứa nên "500" tìm được 50000, 1500…)', () => {
    expect(normalizeQtyKeyword('500')).toBe('500');
    expect(normalizeQtyKeyword('  500  ')).toBe('500');
    expect(normalizeQtyKeyword('12.5')).toBe('12.5');
  });

  it('khớp cách màn danh sách hiển thị số (vi-VN: "." ngăn nghìn, "," thập phân): gõ "50.000" tìm số 50000', () => {
    expect(normalizeQtyKeyword('50.000')).toBe('50000');
    expect(normalizeQtyKeyword('1.234.567')).toBe('1234567');
    expect(normalizeQtyKeyword('1.234,5')).toBe('1234.5');
  });

  it('dấu phẩy thập phân đổi thành dấu chấm — backend so khớp theo chuỗi số với dấu chấm', () => {
    expect(normalizeQtyKeyword('12,5')).toBe('12.5');
    expect(normalizeQtyKeyword('0,5')).toBe('0.5');
  });

  it('bỏ khoảng trắng giữa các chữ số (kiểu "50 000")', () => {
    expect(normalizeQtyKeyword('50 000')).toBe('50000');
    expect(normalizeQtyKeyword(' 1 234 ')).toBe('1234');
  });

  it('một dấu chấm + đúng 3 chữ số sau nó được hiểu là ngăn nghìn (như cách hiển thị), còn khác 3 chữ số là thập phân', () => {
    expect(normalizeQtyKeyword('1.500')).toBe('1500');
    expect(normalizeQtyKeyword('1.5')).toBe('1.5');
    expect(normalizeQtyKeyword('1.50')).toBe('1.50');
    expect(normalizeQtyKeyword('1.5000')).toBe('1.5000');
  });

  it('chữ không phải số giữ nguyên để backend không khớp dòng nào (không đoán ý người dùng)', () => {
    expect(normalizeQtyKeyword('abc')).toBe('abc');
    expect(normalizeQtyKeyword(' kg ')).toBe('kg');
  });
});
