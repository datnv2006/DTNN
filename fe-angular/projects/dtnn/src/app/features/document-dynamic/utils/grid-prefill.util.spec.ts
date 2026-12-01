import { fixedSingleRow, isFixedSingleRowGrid, prefilledGridRows } from './grid-prefill.util';

describe('prefilledGridRows — dòng lưới dựng sẵn khi Thêm mới (checklist xuất hàng 7.2, 8.1)', () => {
  it('BBHD dựng sẵn 7 dòng Thành phần theo thứ tự Mẫu 17: 4 dòng Chi cục rồi 3 dòng Điểm kho, chỉ có Chức vụ', () => {
    const rows = prefilledGridRows('export', 'BBHD', 'MEMBERS');

    expect(rows.map((r) => r['MEMBER_POSITION'])).toEqual([
      'Phó Chi cục trưởng',
      'Kế toán trưởng',
      'Trưởng phòng KTBQ',
      'Kỹ thuật viên bảo quản (P.KTBQ)',
      'Phó trưởng Điểm kho, phụ trách',
      'Kỹ thuật viên bảo quản (điểm kho)',
      'Thủ kho',
    ]);
    expect(rows.every((r) => Object.keys(r).length === 1)).toBeTrue();
  });

  it('BCKQ dựng sẵn 3 dòng đính kèm', () => {
    expect(prefilledGridRows('export', 'BCKQ', 'ATTACHMENT').map((r) => r['ATTACH_NOTE'])).toEqual([
      'Quyết định giao nhiệm vụ xuất hàng',
      'Hợp đồng mua bán số 01/HĐMB',
      'Biên bản kiểm nghiệm chất lượng',
    ]);
  });

  it('không phân biệt hoa thường; loại / lưới khác và chiều nhập không dựng sẵn', () => {
    expect(prefilledGridRows('EXPORT', 'bbhd', 'members')).toHaveSize(7);
    expect(prefilledGridRows('export', 'PXK', 'GOODS')).toEqual([]);
    expect(prefilledGridRows('export', 'BBHD', 'ATTACHMENT')).toEqual([]);
    expect(prefilledGridRows('import', 'BCKQ', 'ATTACHMENT')).toEqual([]);
    expect(prefilledGridRows('export', null, 'ATTACHMENT')).toEqual([]);
  });

  it('mỗi lần trả bản sao mới: sửa dòng không làm đổi lần dựng sau', () => {
    const first = prefilledGridRows('export', 'BCKQ', 'ATTACHMENT');
    first[0]['ATTACH_NOTE'] = 'đã sửa';

    expect(prefilledGridRows('export', 'BCKQ', 'ATTACHMENT')[0]['ATTACH_NOTE']).toBe('Quyết định giao nhiệm vụ xuất hàng');
  });
});

describe('grid-prefill.util — lưới đúng 1 dòng cố định (PNK 1 mặt hàng, A#16)', () => {
  const pnkGoods = {
    minRows: 1,
    maxRows: 1,
    sourceKind: 'MANUAL',
    cols: [{ fieldKey: 'GOODS_ID' }, { fieldKey: 'ACTUAL_QTY' }],
  };

  it('MIN_ROWS = MAX_ROWS = 1, nhập tay ⇒ dựng sẵn 1 dòng trống đủ cột', () => {
    expect(isFixedSingleRowGrid(pnkGoods)).toBeTrue();
    expect(fixedSingleRow(pnkGoods)).toEqual([{ GOODS_ID: '', ACTUAL_QTY: '' }]);
    expect(isFixedSingleRowGrid({ ...pnkGoods, sourceKind: null })).toBeTrue();
  });

  it('lưới có nguồn SQL (BBKTSL tự nạp 1 dòng theo HĐ) hoặc giới hạn khác ⇒ không dựng, không khoá', () => {
    for (const grid of [
      { ...pnkGoods, sourceKind: 'sql' },
      { ...pnkGoods, minRows: 0 },
      { ...pnkGoods, maxRows: null },
      { ...pnkGoods, maxRows: 2 },
      null,
      undefined,
    ]) {
      expect(isFixedSingleRowGrid(grid)).toBeFalse();
      expect(fixedSingleRow(grid)).toEqual([]);
    }
  });
});
