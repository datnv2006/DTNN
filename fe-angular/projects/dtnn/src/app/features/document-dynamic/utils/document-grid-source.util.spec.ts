import { gridHasData, replacingLosesUserData, toGridSourceRows } from './document-grid-source.util';

describe('document-grid-source.util', () => {
  describe('toGridSourceRows', () => {
    const cols = ['GOODS_ID', 'MFG_YEAR', 'ORIGIN', 'ACTUAL_QTY'];

    it('điền đủ mọi cột của lưới, cột nguồn không cấp để rỗng', () => {
      expect(toGridSourceRows(cols, [{ GOODS_ID: '12', MFG_YEAR: 2026, ORIGIN: 'Việt Nam' }])).toEqual([
        { GOODS_ID: '12', MFG_YEAR: '2026', ORIGIN: 'Việt Nam', ACTUAL_QTY: '' },
      ]);
    });

    it('bỏ khoá không phải cột lưới, không phân biệt hoa thường', () => {
      expect(toGridSourceRows(cols, [{ goods_id: '7', KHONG_CO: 'x' }])).toEqual([
        { GOODS_ID: '7', MFG_YEAR: '', ORIGIN: '', ACTUAL_QTY: '' },
      ]);
    });

    it('loại dòng rỗng và coi null là rỗng', () => {
      expect(toGridSourceRows(cols, [{ GOODS_ID: null }, {}, { GOODS_ID: '1' }])).toHaveSize(1);
    });

    it('cắt theo maxRows khi > 0, bỏ qua khi 0 hoặc null', () => {
      const src = [{ GOODS_ID: '1' }, { GOODS_ID: '2' }, { GOODS_ID: '3' }];
      expect(toGridSourceRows(cols, src, 2)).toHaveSize(2);
      expect(toGridSourceRows(cols, src, 0)).toHaveSize(3);
      expect(toGridSourceRows(cols, src, null)).toHaveSize(3);
    });

    it('nguồn null/undefined ⇒ không có dòng', () => {
      expect(toGridSourceRows(cols, null)).toEqual([]);
      expect(toGridSourceRows(cols, undefined)).toEqual([]);
    });
  });

  describe('gridHasData', () => {
    it('rỗng hoặc chỉ toàn ô trống ⇒ false', () => {
      expect(gridHasData([])).toBe(false);
      expect(gridHasData([{ A: '', B: '  ' }])).toBe(false);
    });

    it('có một ô mang giá trị ⇒ true', () => {
      expect(gridHasData([{ A: '', B: 'x' }])).toBe(true);
    });
  });

  describe('replacingLosesUserData', () => {
    const generated = [{ GOODS_ID: '12', ACTUAL_QTY: '' }];

    it('dòng cũ chỉ có cột do nguồn cấp ⇒ không mất dữ liệu người dùng', () => {
      expect(replacingLosesUserData([{ GOODS_ID: '9', ACTUAL_QTY: '' }], generated)).toBe(false);
    });

    it('dòng cũ có ô người dùng nhập (cột nguồn không cấp) ⇒ mất dữ liệu', () => {
      expect(replacingLosesUserData([{ GOODS_ID: '9', ACTUAL_QTY: '100' }], generated)).toBe(true);
    });

    it('lưới cũ trống ⇒ không mất gì', () => {
      expect(replacingLosesUserData([], generated)).toBe(false);
      expect(replacingLosesUserData(null, generated)).toBe(false);
    });
  });
});
