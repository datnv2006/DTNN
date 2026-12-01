import { FormControl } from '@angular/forms';
import { buildWarehouseTree, codeName, findWarehouseNode } from './ministry-options';
import { calcAmount, dateWindow, dateWindowValidator, positiveValidator } from './ministry-form.util';

describe('calcAmount', () => {
  it('Giá trị = Số lượng × Đơn giá, tính trên số nguyên', () => {
    expect(calcAmount(12, 1500)).toBe(18000);
    expect(calcAmount(99_999, 99_999)).toBe(9_999_800_001);
  });

  it('thiếu một vế → null (ô Giá trị để trống)', () => {
    expect(calcAmount(null, 5)).toBeNull();
    expect(calcAmount(5, undefined)).toBeNull();
  });
});

describe('dateWindowValidator', () => {
  const now = new Date(2026, 9, 28);
  const validator = dateWindowValidator(() => ({ ...dateWindow(7, now), days: 7 }));
  const check = (d: Date | null) => validator(new FormControl(d));

  it('trong khoảng [hôm nay − N, hôm nay] → hợp lệ', () => {
    expect(check(new Date(2026, 9, 28))).toBeNull();
    expect(check(new Date(2026, 9, 21))).toBeNull();
  });

  it('ngày tương lai → futureDate kèm ngày hiện tại dd/MM/yyyy', () => {
    expect(check(new Date(2026, 9, 29))).toEqual({ futureDate: { max: '28/10/2026' } });
  });

  it('cũ hơn N ngày → pastWindow kèm khoảng cho phép và N', () => {
    expect(check(new Date(2026, 9, 20))).toEqual({
      pastWindow: { min: '21/10/2026', max: '28/10/2026', days: 7 },
    });
  });

  it('trống → để Validators.required lo', () => {
    expect(check(null)).toBeNull();
  });
});

describe('positiveValidator', () => {
  it('0 không hợp lệ, > 0 hợp lệ, trống để required lo', () => {
    expect(positiveValidator(new FormControl(0))).toEqual({ positive: true });
    expect(positiveValidator(new FormControl(1))).toBeNull();
    expect(positiveValidator(new FormControl(null))).toBeNull();
  });
});

describe('ministry options', () => {
  it('codeName ghép "Mã — Tên", thiếu một vế thì chỉ hiện vế còn lại', () => {
    expect(codeName('K1', 'Kho 1')).toBe('K1 — Kho 1');
    expect(codeName(null, 'Kho 1')).toBe('Kho 1');
    expect(codeName('K1', '')).toBe('K1');
  });

  it('buildWarehouseTree dựng cây theo parentId; nút mồ côi nằm ở gốc; chọn được nút mọi cấp', () => {
    const tree = buildWarehouseTree([
      { value: 1, label: 'Chi cục', code: 'CC' },
      { value: 2, label: 'Kho', code: 'K', parentId: 1 },
      { value: 3, label: 'Ngăn', code: 'N', parentId: 2 },
      { value: 9, label: 'Lạc', code: 'L', parentId: 99 },
    ]);
    expect(tree.map((n) => n.data)).toEqual([1, 9]);
    expect(findWarehouseNode(tree, 3)?.label).toBe('N — Ngăn');
    expect(findWarehouseNode(tree, 404)).toBeNull();
  });

  it('BE chưa trả parentId → cây phẳng, vẫn chọn được', () => {
    const tree = buildWarehouseTree([
      { value: 1, label: 'A', code: 'A' },
      { value: 2, label: 'B', code: 'B' },
    ]);
    expect(tree.length).toBe(2);
  });
});

describe('codeName không ghép đôi', () => {
  it('Tên đã là "Mã — Tên" (BE dựng sẵn) thì giữ nguyên', () => {
    expect(codeName('K1', 'K1 — Kho 1')).toBe('K1 — Kho 1');
  });
});
