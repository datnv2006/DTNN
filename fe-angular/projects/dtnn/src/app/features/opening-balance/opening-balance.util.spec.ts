import { HttpErrorResponse } from '@angular/common/http';
import { SilentHttpError } from '@core/silent-error.interceptor';
import type { OpeningBalanceLocation, OpeningBalanceOptions } from './opening-balance.dto';
import { buildingsUnder, childrenOf, errorLines, indexLocations, pathOf, sites, toLine, toRows } from './opening-balance.util';

const LOCATIONS: OpeningBalanceLocation[] = [
  { id: 1, parentId: null, code: 'DK1', name: 'Điểm kho 1', level: 'SITE', usableArea: null },
  { id: 2, parentId: 1, code: 'NK1', name: 'Nhà kho 1', level: 'BUILDING', usableArea: 150 },
  { id: 7, parentId: 2, code: 'NK1A', name: 'Nhà kho 1A', level: 'BUILDING', usableArea: null },
  { id: 3, parentId: 2, code: 'NG1', name: 'Ngăn 1', level: 'COMPARTMENT', usableArea: null },
  { id: 4, parentId: 3, code: 'LO1', name: 'Lô 1', level: 'LOT', usableArea: 100 },
  { id: 8, parentId: 7, code: 'NG9', name: 'Ngăn 9', level: 'COMPARTMENT', usableArea: null },
];
const OPTIONS: OpeningBalanceOptions = {
  locations: LOCATIONS,
  goods: [{ id: 10, code: 'G10', name: 'Gạo', uom: 'tan', uomName: 'Tấn', requireArea: false }],
};

describe('opening-balance.util', () => {
  it('pathOf: Lô dựng đủ Điểm kho · Nhà kho · Ngăn · Lô; Ngăn dưới nhà kho lồng lấy nhà kho gần nhất', () => {
    const index = indexLocations(LOCATIONS);
    expect(pathOf(index, 4)).toEqual({ siteId: 1, buildingId: 2, compartmentId: 3, lotId: 4 });
    expect(pathOf(index, 8)).toEqual({ siteId: 1, buildingId: 7, compartmentId: 8, lotId: null });
    expect(pathOf(index, null)).toEqual({ siteId: null, buildingId: null, compartmentId: null, lotId: null });
  });

  it('cascade: Nhà kho gộp kho con có thụt lề, Ngăn/Lô theo cấp cha', () => {
    expect(sites(LOCATIONS)).toEqual([{ value: 1, label: 'Điểm kho 1' }]);
    expect(buildingsUnder(LOCATIONS, 1)).toEqual([
      { value: 2, label: 'Nhà kho 1' },
      { value: 7, label: '— Nhà kho 1A' },
    ]);
    expect(buildingsUnder(LOCATIONS, null)).toEqual([]);
    expect(childrenOf(LOCATIONS, 2, 'COMPARTMENT')).toEqual([{ value: 3, label: 'Ngăn 1' }]);
    expect(childrenOf(LOCATIONS, 3, 'LOT')).toEqual([{ value: 4, label: 'Lô 1' }]);
  });

  it('toRows / toLine: tên hiển thị theo danh mục, gửi BE chỉ trường lưu', () => {
    const [row] = toRows([{ id: 5, warehouseId: 4, goodsId: 10, unitPrice: 1000, qty: 3, consumed: true }], OPTIONS, 9);
    expect(row.key).toBe(9);
    expect([row.siteName, row.buildingName, row.compartmentName, row.lotName]).toEqual([
      'Điểm kho 1',
      'Nhà kho 1',
      'Ngăn 1',
      'Lô 1',
    ]);
    expect(row.goodsLabel).toBe('G10 - Gạo');
    expect(row.uomLabel).toBe('Tấn');
    expect(toLine(row)).toEqual({ id: 5, warehouseId: 4, goodsId: 10, unitPrice: 1000, qty: 3, usedArea: null });
  });

  it('errorLines: tách lỗi nhiều dòng của BE, kể cả lỗi đã giấu toast', () => {
    const response = new HttpErrorResponse({ status: 400, error: { message: 'Dòng 1: a\nDòng 2: b\n' } });
    expect(errorLines(response)).toEqual(['Dòng 1: a', 'Dòng 2: b']);
    expect(errorLines(new SilentHttpError(response))).toEqual(['Dòng 1: a', 'Dòng 2: b']);
    expect(errorLines(null)).toEqual([]);
  });
});
