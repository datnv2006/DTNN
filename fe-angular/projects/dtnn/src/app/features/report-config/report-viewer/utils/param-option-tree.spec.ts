import { buildParamOptionTree, filterParamOptionTree } from './param-option-tree';

describe('buildParamOptionTree', () => {
  const rows = [
    { VALUE: '5', LABEL: 'Cục Dự trữ Nhà nước', PARENT_VALUE: null },
    { VALUE: '6', LABEL: '   Chi cục Dự trữ Hà Nội', PARENT_VALUE: '5' },
    { VALUE: '9', LABEL: '      Điểm kho Phúc Lý', PARENT_VALUE: '6' },
    { VALUE: '141', LABEL: 'Chi cục Sơn Tây', PARENT_VALUE: '999' },
  ];

  it('dựng cây theo PARENT_VALUE, bỏ thụt đầu nhãn, cha không có trong danh sách thì là gốc', () => {
    const tree = buildParamOptionTree(rows, 'VALUE', 'LABEL');

    expect(tree.roots.map((n) => n.key)).toEqual(['5', '141']);
    expect(tree.roots[0].expanded).toBeTrue();
    expect(tree.roots[0].children?.[0].label).toBe('Chi cục Dự trữ Hà Nội');
    expect(tree.roots[0].children?.[0].children?.[0].key).toBe('9');
    expect(tree.byKey.get('9')?.leaf).toBeTrue();
  });

  it('không có cột PARENT_VALUE thì mọi dòng là gốc; thiếu binding thì lấy cột đầu', () => {
    const tree = buildParamOptionTree([{ A: 1, B: 'x' }, { A: 2, B: 'y' }]);

    expect(tree.roots.map((n) => n.key)).toEqual(['1', '2']);
    expect(tree.roots[0].label).toBe('1');
  });

  it('danh sách rỗng', () => {
    expect(buildParamOptionTree([]).roots).toEqual([]);
  });

  it('tìm không dấu giữ node khớp và đúng các cấp cha, gồm chữ Đ', () => {
    const tree = buildParamOptionTree(rows, 'VALUE', 'LABEL');
    const filtered = filterParamOptionTree(tree.roots, 'diem kho phuc ly');
    expect(filtered.map((n) => n.key)).toEqual(['5']);
    expect(filtered[0].children?.[0].children?.[0].key).toBe('9');
    expect(filtered[0].expanded).toBeTrue();
  });

  it('tìm có dấu xen không dấu vẫn giữ toàn bộ cây con của nhóm khớp', () => {
    const tree = buildParamOptionTree(rows, 'VALUE', 'LABEL');
    const filtered = filterParamOptionTree(tree.roots, 'chi cuc Dự trữ ha noi');
    expect(filtered[0].children?.[0].key).toBe('6');
    expect(filtered[0].children?.[0].children?.[0].key).toBe('9');
    expect(tree.roots).toHaveSize(2);
  });

  it('bỏ tìm kiếm trả lại cây gốc và không có kết quả trả mảng rỗng', () => {
    const tree = buildParamOptionTree(rows, 'VALUE', 'LABEL');
    expect(filterParamOptionTree(tree.roots, '')).toBe(tree.roots);
    expect(filterParamOptionTree(tree.roots, 'khong ton tai')).toEqual([]);
  });
});
