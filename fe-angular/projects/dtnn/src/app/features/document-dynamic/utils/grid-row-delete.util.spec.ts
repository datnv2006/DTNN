import { GRID_DEL_ROW_UNLOCKED_ONLY, isGridRowDeletable } from './grid-row-delete.util';

/** BB kiểm kê thêm hàng thừa (BA chốt vòng 8 Q10, vòng 9 Q5): dòng nạp khoá + không xoá, dòng thêm tay sửa / xoá được. */
describe('isGridRowDeletable', () => {
  const cols = [
    { readonlyWhen: "NH_SOURCE_ROW='1'" },
    { readonlyWhen: 'ALWAYS' },
    { readonlyWhen: null },
    { readonlyWhen: "NH_SOURCE_ROW='1'", visibleWhen: 'FALSE' },
  ];
  const header = () => ({});

  it('ALLOW_DEL_ROW = 2: dòng có ô khoá theo điều kiện của dòng thì không xoá, dòng thêm tay xoá được', () => {
    const grid = { allowDelRow: GRID_DEL_ROW_UNLOCKED_ONLY, cols };
    expect(isGridRowDeletable(grid, { NH_SOURCE_ROW: '1' }, header)).toBeFalse();
    expect(isGridRowDeletable(grid, { NH_SOURCE_ROW: '' }, header)).toBeTrue();
    expect(isGridRowDeletable(grid, {}, header)).toBeTrue();
  });

  it('ALLOW_DEL_ROW = 0 / 1 giữ nghĩa cũ: cấp dòng không chặn (cột xóa do cấp lưới quyết)', () => {
    expect(isGridRowDeletable({ allowDelRow: 1, cols }, { NH_SOURCE_ROW: '1' }, header)).toBeTrue();
    expect(isGridRowDeletable({ allowDelRow: 0, cols }, { NH_SOURCE_ROW: '1' }, header)).toBeTrue();
    expect(isGridRowDeletable(null, { NH_SOURCE_ROW: '1' }, header)).toBeTrue();
  });

  it('điều kiện đọc cả đầu form: đầu form khoá thì mọi dòng không xoá', () => {
    const grid = { allowDelRow: GRID_DEL_ROW_UNLOCKED_ONLY, cols: [{ readonlyWhen: "LOCKED='1'" }] };
    expect(isGridRowDeletable(grid, {}, () => ({ LOCKED: '1' }))).toBeFalse();
    expect(isGridRowDeletable(grid, {}, () => ({ LOCKED: '0' }))).toBeTrue();
  });
});
