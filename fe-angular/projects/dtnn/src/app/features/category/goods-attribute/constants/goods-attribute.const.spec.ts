import {
  buildGoodsNameOptions,
  buildSpecOptions,
  GoodsRow,
  isSpecApplicableCategory,
  normalizeVietnamese,
} from './goods-attribute.const';

describe('goods-attribute.const — cascade Tên hàng / Quy cách', () => {
  const rows: GoodsRow[] = [
    { id: 10, name: 'Áo phao', parentId: null },
    { id: 11, name: 'Xuồng cao su' },
    { id: 20, name: 'Áo phao người lớn', parentId: 10 },
    { id: 21, name: 'Áo phao trẻ em', parentId: 10 },
    { id: 30, name: 'Xuồng 4 chỗ', parentId: 11 },
    { id: 40, name: '   ', parentId: null },
  ];

  it('Tên hàng: "Tất cả" (0) rồi CHỈ các dòng không có parentId (bỏ cấp 3 và dòng tên rỗng)', () => {
    const opts = buildGoodsNameOptions(rows, 'Tất cả');

    expect(opts.map((o) => o.value)).toEqual([0, 10, 11]);
    expect(opts[0].label).toBe('Tất cả');
  });

  it('Quy cách: "Tất cả" rồi CHỈ các dòng có parentId = Tên hàng đã chọn', () => {
    expect(buildSpecOptions(rows, 10, 'Tất cả').map((o) => o.value)).toEqual([0, 20, 21]);
    expect(buildSpecOptions(rows, 11, 'Tất cả').map((o) => o.value)).toEqual([0, 30]);
  });

  it('Quy cách: Tên hàng chưa chọn / Tất cả / không có cấp 3 ⇒ chỉ còn "Tất cả"', () => {
    expect(buildSpecOptions(rows, 0, 'Tất cả').map((o) => o.value)).toEqual([0]);
    expect(buildSpecOptions(rows, null, 'Tất cả').map((o) => o.value)).toEqual([0]);
    expect(buildSpecOptions(rows, 999, 'Tất cả').map((o) => o.value)).toEqual([0]);
  });

  it('parentId đến dạng chuỗi vẫn khớp Tên hàng số', () => {
    const r = [{ id: 5, name: 'Cấp 3', parentId: '10' as unknown as number }];
    expect(buildSpecOptions(r, 10, 'Tất cả').map((o) => o.value)).toEqual([0, 5]);
  });
});

describe('goods-attribute.const — hiện ô Quy cách theo tên loại hàng', () => {
  it('bỏ dấu + hạ chữ thường, đổi đ → d', () => {
    expect(normalizeVietnamese('  Vật tư ĐỘNG viên ')).toBe('vat tu dong vien');
  });

  it('hai loại Vật tư ⇒ hiện', () => {
    expect(isSpecApplicableCategory('Vật tư, thiết bị cứu hộ, cứu nạn')).toBeTrue();
    expect(isSpecApplicableCategory('Vật tư thông dụng động viên công nghiệp')).toBeTrue();
    expect(isSpecApplicableCategory('VẬT TƯ thông dụng')).toBeTrue();
  });

  it('Lương thực / Muối trắng / Tất cả / rỗng ⇒ ẩn', () => {
    expect(isSpecApplicableCategory('Lương thực')).toBeFalse();
    expect(isSpecApplicableCategory('Muối trắng')).toBeFalse();
    expect(isSpecApplicableCategory('Tất cả')).toBeFalse();
    expect(isSpecApplicableCategory(null)).toBeFalse();
    expect(isSpecApplicableCategory('')).toBeFalse();
  });
});
