import {
  DocLookupConfig,
  findLookupFor,
  isLookupApplicable,
  lookupEditMode,
  parseVietnameseDate,
  planLookupFill,
  toLookupControlValue,
} from './doc-lookup.util';

const isoToDate = (v: unknown): Date | null => {
  if (typeof v !== 'string' || !/^\d{4}-\d{2}-\d{2}/.test(v)) {
    return null;
  }
  const [y, m, d] = v.slice(0, 10).split('-').map(Number);
  return new Date(y, m - 1, d);
};

describe('doc-lookup.util', () => {
  describe('findLookupFor', () => {
    const lookups: DocLookupConfig[] = [
      { triggerField: 'CONTRACT_NO', fillMode: 'OVERWRITE' },
      { triggerField: 'SUPPLIER', status: 0 },
    ];

    it('tìm theo trường kích hoạt, bỏ cấu hình hết hiệu lực', () => {
      expect(findLookupFor(lookups, 'CONTRACT_NO')?.fillMode).toBe('OVERWRITE');
      expect(findLookupFor(lookups, 'SUPPLIER')).toBeUndefined();
      expect(findLookupFor(lookups, 'OTHER')).toBeUndefined();
      expect(findLookupFor(undefined, 'CONTRACT_NO')).toBeUndefined();
    });

    it('thiếu onEditMode ⇒ KEEP_SNAPSHOT', () => {
      expect(lookupEditMode({ triggerField: 'A' })).toBe('KEEP_SNAPSHOT');
      expect(lookupEditMode({ triggerField: 'A', onEditMode: 'refetch' })).toBe('REFETCH');
    });
  });

  describe('planLookupFill', () => {
    const incoming = { GOODS_NAME: 'Gạo', SUPPLIER: 'ABC', QTY: 5, NOTE: '', SKIP: 'x' };
    const current = { GOODS_NAME: 'Đã nhập tay', SUPPLIER: '', QTY: null };
    const allowed = (k: string) => k !== 'SKIP';

    it('FILL_IF_EMPTY chỉ điền ô đang trống', () => {
      expect(planLookupFill('FILL_IF_EMPTY', incoming, current, allowed)).toEqual({ SUPPLIER: 'ABC', QTY: 5 });
      expect(planLookupFill(undefined, incoming, current, allowed)).toEqual({ SUPPLIER: 'ABC', QTY: 5 });
    });

    it('OVERWRITE ghi đè mọi ô có giá trị, vẫn bỏ giá trị rỗng và ô không được phép', () => {
      expect(planLookupFill('overwrite', incoming, current, allowed)).toEqual({
        GOODS_NAME: 'Gạo',
        SUPPLIER: 'ABC',
        QTY: 5,
      });
    });
  });

  describe('parseVietnameseDate', () => {
    it('đọc dd/MM/yyyy theo ngày-tháng, không theo kiểu Mỹ', () => {
      const d = parseVietnameseDate('05/03/2026');
      expect([d?.getFullYear(), d?.getMonth(), d?.getDate()]).toEqual([2026, 2, 5]);
    });

    it('từ chối ngày không có thật hoặc sai dạng', () => {
      expect(parseVietnameseDate('31/02/2026')).toBeNull();
      expect(parseVietnameseDate('2026-03-05')).toBeNull();
      expect(parseVietnameseDate(20260305)).toBeNull();
    });
  });

  describe('toLookupControlValue', () => {
    it('ô ngày nhận cả dd/MM/yyyy lẫn ISO; sai dạng ⇒ null', () => {
      expect((toLookupControlValue('DATE', 'DATE', '05/03/2026', isoToDate) as Date).getMonth()).toBe(2);
      expect((toLookupControlValue('DATE', 'DATE', '2026-03-05T00:00:00', isoToDate) as Date).getDate()).toBe(5);
      expect(toLookupControlValue('DATE', 'DATE', 'hôm qua', isoToDate)).toBeNull();
    });

    it('ô số đổi sang number; không phải số ⇒ null để bỏ qua ô', () => {
      expect(toLookupControlValue('NUMBER', 'NUMBER', '1200.5', isoToDate)).toBe(1200.5);
      expect(toLookupControlValue('INPUT', 'NUMBER', 7, isoToDate)).toBe(7);
      expect(toLookupControlValue('NUMBER', 'NUMBER', '12abc', isoToDate)).toBeNull();
    });

    it('ô chữ giữ nguyên; object ghi ra JSON', () => {
      expect(toLookupControlValue('INPUT', 'STRING', 'Gạo', isoToDate)).toBe('Gạo');
      expect(toLookupControlValue('INPUT', 'STRING', { a: 1 }, isoToDate)).toBe('{"a":1}');
    });
  });

  describe('isLookupApplicable', () => {
    it('không khai APPLY_WHEN ⇒ luôn chạy', () => {
      expect(isLookupApplicable({ triggerField: 'LOT_ID' }, { INSPECTION_KIND: '0' })).toBe(true);
      expect(isLookupApplicable({ triggerField: 'LOT_ID', applyWhen: '  ' }, {})).toBe(true);
    });

    it("INSPECTION_KIND <> '0': chỉ chạy khi kiểm tra trong kho", () => {
      const lookup: DocLookupConfig = { triggerField: 'LOT_ID', applyWhen: "INSPECTION_KIND <> '0'" };
      expect(isLookupApplicable(lookup, { INSPECTION_KIND: '0' })).toBe(false);
      expect(isLookupApplicable(lookup, { INSPECTION_KIND: '1' })).toBe(true);
      expect(isLookupApplicable(lookup, { INSPECTION_KIND: '3' })).toBe(true);
    });
  });
});
