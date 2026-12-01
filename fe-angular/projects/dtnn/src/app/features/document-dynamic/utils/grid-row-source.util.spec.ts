import {
  buildSourceParams,
  gridSourceParams,
  isGridSourceParent,
  isSqlSourceGrid,
  mergeSourceRows,
  rowIdentityKeys,
  toGridRows,
} from './grid-row-source.util';

describe('grid-row-source.util — lưới có nguồn (SOURCE_KIND = SQL)', () => {
  const cols = [{ fieldKey: 'GOODS_ID' }, { fieldKey: 'MFG_YEAR' }, { fieldKey: 'ACTUAL_QTY' }];

  describe('isSqlSourceGrid', () => {
    it('chỉ lưới SQL mới sinh dòng; MANUAL / STOCK / trống giữ nhập tay như cũ', () => {
      expect(isSqlSourceGrid({ gridKey: 'GOODS', sourceKind: 'SQL' })).toBeTrue();
      expect(isSqlSourceGrid({ gridKey: 'GOODS', sourceKind: ' sql ' })).toBeTrue();
      expect(isSqlSourceGrid({ gridKey: 'GOODS', sourceKind: 'MANUAL' })).toBeFalse();
      expect(isSqlSourceGrid({ gridKey: 'SERIAL', sourceKind: 'STOCK' })).toBeFalse();
      expect(isSqlSourceGrid({ gridKey: 'GOODS' })).toBeFalse();
      expect(isSqlSourceGrid({ gridKey: 'GOODS', sourceKind: null })).toBeFalse();
      expect(isSqlSourceGrid(null)).toBeFalse();
    });
  });

  describe('ô cha', () => {
    it('bỏ trống/trùng trong sourceParams', () => {
      expect(gridSourceParams({ gridKey: 'G', sourceParams: ['CONTRACT_NO', ' ', 'CONTRACT_NO'] })).toEqual(['CONTRACT_NO']);
      expect(gridSourceParams({ gridKey: 'G' })).toEqual([]);
    });

    it('nhận ô cha không phân biệt hoa thường; lưới không phải SQL thì không bao giờ là ô cha', () => {
      const g = { gridKey: 'GOODS', sourceKind: 'SQL', sourceParams: ['CONTRACT_NO'] };
      expect(isGridSourceParent(g, 'CONTRACT_NO')).toBeTrue();
      expect(isGridSourceParent(g, 'contract_no')).toBeTrue();
      expect(isGridSourceParent(g, 'DECISION_NO')).toBeFalse();
      expect(isGridSourceParent({ ...g, sourceKind: 'MANUAL' }, 'CONTRACT_NO')).toBeFalse();
    });
  });

  describe('toGridRows', () => {
    it('đủ mọi cột của lưới; cột nguồn không trả để trống cho người dùng nhập; khoá theo fieldKey của cột', () => {
      expect(toGridRows(cols, [{ GOODS_ID: '12', MFG_YEAR: '2026' }])).toEqual([
        { GOODS_ID: '12', MFG_YEAR: '2026', ACTUAL_QTY: '' },
      ]);
    });

    it('khoá backend trả khác hoa thường vẫn khớp cột; null thành chuỗi rỗng', () => {
      expect(toGridRows([{ fieldKey: 'origin' }], [{ ORIGIN: null }])).toEqual([{ origin: '' }]);
    });

    it('kết quả rỗng/null ⇒ không dòng nào', () => {
      expect(toGridRows(cols, [])).toEqual([]);
      expect(toGridRows(cols, null)).toEqual([]);
    });
  });

  describe('mergeSourceRows — đổi ô cha không mất phần đã nhập', () => {
    it('dòng còn trong nguồn giữ nguyên (cả số liệu nhập tay); dòng mới thêm; dòng không còn thì bỏ', () => {
      const oldRows = [
        { COMPARTMENT_ID: '12', HANDOVER_QTY: '50' },
        { COMPARTMENT_ID: '13', HANDOVER_QTY: '70' },
      ];
      const newRows = [
        { COMPARTMENT_ID: '12', HANDOVER_QTY: '' },
        { COMPARTMENT_ID: '15', HANDOVER_QTY: '' },
      ];
      const merged = mergeSourceRows(oldRows, newRows, ['COMPARTMENT_ID']);
      expect(merged).toEqual([
        { COMPARTMENT_ID: '12', HANDOVER_QTY: '50' },
        { COMPARTMENT_ID: '15', HANDOVER_QTY: '' },
      ]);
      expect(merged[0]).toBe(oldRows[0]);
    });

    it('2 dòng cũ cùng khoá thì mỗi dòng mới chỉ lấy lại 1 dòng cũ', () => {
      const a = { GOODS_ID: '1', QTY: '5' };
      const b = { GOODS_ID: '1', QTY: '7' };
      const merged = mergeSourceRows([a, b], [{ GOODS_ID: '1', QTY: '' }, { GOODS_ID: '1', QTY: '' }], ['GOODS_ID']);
      expect(merged[0]).toBe(a);
      expect(merged[1]).toBe(b);
    });

    it('không có cột nguồn để nhận diện ⇒ thay toàn bộ bằng dòng mới', () => {
      expect(mergeSourceRows([{ A: '1' }], [{ A: '' }], [])).toEqual([{ A: '' }]);
    });
  });

  describe('buildSourceParams', () => {
    it('chỉ thiếu khi MỌI ô cha trống; ô cha trống còn lại gửi chuỗi rỗng (tick Ngăn chưa chọn Lô vẫn sinh dòng)', () => {
      expect(buildSourceParams(['COMPARTMENT_ID', 'LOT_ID'], { COMPARTMENT_ID: ['12', '15'], LOT_ID: null })).toEqual({
        COMPARTMENT_ID: '12,15',
        LOT_ID: '',
      });
      expect(buildSourceParams(['COMPARTMENT_ID', 'LOT_ID'], { COMPARTMENT_ID: [], LOT_ID: '' })).toBeNull();
      expect(buildSourceParams(['CONTRACT_NO'], { CONTRACT_NO: '  ' })).toBeNull();
      expect(buildSourceParams(['CONTRACT_NO'], { CONTRACT_NO: 'HD-01' })).toEqual({ CONTRACT_NO: 'HD-01' });
    });

    it('lưới không có ô cha (3 dòng mặc định) ⇒ tham số rỗng, vẫn gọi', () => {
      expect(buildSourceParams([], {})).toEqual({});
    });

    it('số / boolean / object đổi chữ giống String(v) trước đây; Date gửi yyyy-MM-dd', () => {
      const d = new Date(2026, 9, 13);
      expect(buildSourceParams(['N', 'B', 'D', 'O'], { N: 9, B: false, D: d, O: { a: 1 } })).toEqual({
        N: '9',
        B: 'false',
        D: '2026-10-13',
        O: '[object Object]',
      });
    });
  });

  describe('rowIdentityKeys', () => {
    it('cột nguồn có trả, trừ cột người dùng tự nhập (số/ngày/ô nhập) — giữ khối lượng đã sửa theo nhãn', () => {
      const bgkCols = [
        { fieldKey: 'STORAGE_LOCATION_NAME', widget: 'LABEL' },
        { fieldKey: 'DOC_QTY', widget: 'NUMBER' },
      ];
      expect(rowIdentityKeys(bgkCols, [{ STORAGE_LOCATION_NAME: 'A3/1', DOC_QTY: 235 }])).toEqual(['STORAGE_LOCATION_NAME']);
    });

    it('cột không có trong kết quả thì không tính', () => {
      const goodsCols = [
        { fieldKey: 'GOODS_ID', widget: 'SELECT' },
        { fieldKey: 'MFG_YEAR', widget: 'LABEL' },
        { fieldKey: 'ACTUAL_QTY', widget: 'NUMBER' },
      ];
      expect(rowIdentityKeys(goodsCols, [{ goods_id: '1', NOT_A_COL: 'x' }, { MFG_YEAR: null }])).toEqual([
        'GOODS_ID',
        'MFG_YEAR',
      ]);
      expect(rowIdentityKeys(goodsCols, [])).toEqual([]);
    });

    it('sửa khối lượng rồi tick thêm ngăn: dòng cũ giữ số đã sửa, dòng mới lấy theo sức chứa', () => {
      const bgkCols = [
        { fieldKey: 'STORAGE_LOCATION_NAME', widget: 'LABEL' },
        { fieldKey: 'DOC_QTY', widget: 'NUMBER' },
      ];
      const edited = { STORAGE_LOCATION_NAME: 'A3/1', DOC_QTY: 200 };
      const result = [
        { STORAGE_LOCATION_NAME: 'A3/1', DOC_QTY: 235 },
        { STORAGE_LOCATION_NAME: 'A4/2', DOC_QTY: 235 },
      ];
      const merged = mergeSourceRows([edited], toGridRows(bgkCols, result), rowIdentityKeys(bgkCols, result));
      expect(merged).toEqual([edited, { STORAGE_LOCATION_NAME: 'A4/2', DOC_QTY: 235 }]);
    });
  });
});
