import { DOC_REGISTER_SAVED_TEXT_CODE, DOC_REGISTER_SAVED_TEXT_ID } from '../constants/doc-register.const';
import type { DocRegisterOption, DocRegisterTreeCategory } from '../dto/doc-register.dto';
import {
  DOC_REGISTER_TREE_ALL,
  buildContractDateMap,
  categoriesWithGoods,
  filterDocRegisterTree,
  formatDateRange,
  goodsOfCategory,
  isDocRegisterEditable,
  isSameTreeSelection,
  mapDocRegisterGoodsOptions,
  mapDocRegisterOptions,
  mapDocRegisterTextOptions,
  withSavedGoodsOption,
  withSavedOption,
  withSavedTextOption,
} from './doc-register.util';

describe('Cột khoảng ngày của lưới Quản lý chứng thư', () => {
  it('có đủ hai ngày thì ghép "dd/mm/yyyy - dd/mm/yyyy" (md dòng 49)', () => {
    expect(formatDateRange('2026-06-03', '2026-06-10')).toBe('03/06/2026 - 10/06/2026');
  });

  it('chỉ có một ngày thì hiện đúng ngày đó, dù là ngày nhận hay ngày trả', () => {
    expect(formatDateRange('2026-06-03', null)).toBe('03/06/2026');
    expect(formatDateRange(null, '2026-06-10')).toBe('10/06/2026');
    expect(formatDateRange(undefined, '2026-06-10')).toBe('10/06/2026');
  });

  it('không có ngày nào (hoặc ngày không đọc được) thì hiện "—"', () => {
    expect(formatDateRange(null, null)).toBe('—');
    expect(formatDateRange('', undefined)).toBe('—');
    expect(formatDateRange('không phải ngày', null)).toBe('—');
  });

  it('hai ngày trùng nhau vẫn ghép đủ, không rút gọn thành một ngày', () => {
    expect(formatDateRange('2026-06-04', '2026-06-04')).toBe('04/06/2026 - 04/06/2026');
  });
});

describe('Cây Loại hàng / Tên hàng — tìm phía FE (md dòng 34)', () => {
  const tree: DocRegisterTreeCategory[] = [
    {
      id: 1,
      name: 'Lương thực',
      count: 7,
      goods: [
        { id: 11, name: 'Gạo tẻ', count: 4 },
        { id: 12, name: 'Thóc tẻ', count: 3 },
      ],
    },
    { id: 2, name: 'Muối trắng', count: 1, goods: [{ id: 21, name: 'Muối ăn', count: 1 }] },
    { id: 3, name: 'Vật tư cứu hộ', count: 0, goods: [] },
  ];

  it('từ khóa trống thì trả nguyên cây', () => {
    expect(filterDocRegisterTree(tree, '')).toEqual(tree);
    expect(filterDocRegisterTree(tree, '   ')).toEqual(tree);
    expect(filterDocRegisterTree(tree, null)).toEqual(tree);
  });

  it('Loại hàng khớp thì hiện ĐỦ Tên hàng con', () => {
    const result = filterDocRegisterTree(tree, 'lương');

    expect(result.map((category) => category.id)).toEqual([1]);
    expect(result[0].goods.map((goods) => goods.id)).toEqual([11, 12]);
  });

  it('chỉ Tên hàng khớp thì hiện Loại hàng cha kèm đúng các Tên hàng khớp', () => {
    const result = filterDocRegisterTree(tree, 'gạo');

    expect(result.map((category) => category.id)).toEqual([1]);
    expect(result[0].goods.map((goods) => goods.id)).toEqual([11]);
  });

  it('không phân biệt dấu và hoa thường: "LUONG THUC", "gao te", "muoi" đều tìm được', () => {
    expect(filterDocRegisterTree(tree, 'LUONG THUC').map((category) => category.id)).toEqual([1]);
    expect(filterDocRegisterTree(tree, 'gao te')[0].goods.map((goods) => goods.id)).toEqual([11]);
    expect(filterDocRegisterTree(tree, 'muoi').map((category) => category.id)).toEqual([2]);
  });

  it('chữ đ / Đ được coi là d như phần còn lại của tiếng Việt', () => {
    const withD: DocRegisterTreeCategory[] = [{ id: 9, name: 'Đường kính', count: 1, goods: [] }];

    expect(filterDocRegisterTree(withD, 'duong')).toHaveSize(1);
    expect(filterDocRegisterTree(withD, 'ĐƯỜNG')).toHaveSize(1);
  });

  it('không khớp gì thì rỗng (màn hiện "Không tìm thấy loại hàng / tên hàng phù hợp.")', () => {
    expect(filterDocRegisterTree(tree, 'xyz-khong-co')).toEqual([]);
  });

  it('Loại hàng khớp mà chưa có Tên hàng nào thì vẫn hiện (kèm "Chưa có tên hàng")', () => {
    const result = filterDocRegisterTree(tree, 'cứu hộ');

    expect(result.map((category) => category.id)).toEqual([3]);
    expect(result[0].goods).toEqual([]);
  });

  it('không làm hỏng cây gốc khi lọc', () => {
    filterDocRegisterTree(tree, 'gạo');

    expect(tree[0].goods).toHaveSize(2);
  });

  it('chỉ mở các Loại hàng còn Tên hàng hiển thị', () => {
    const result = filterDocRegisterTree(tree, 'tẻ');

    expect(categoriesWithGoods(result)).toEqual(new Set([1]));
    expect(categoriesWithGoods(tree)).toEqual(new Set([1, 2]));
  });
});

describe('Nút đang chọn trên cây', () => {
  it('"Tất cả chứng thư" là cả hai khóa null', () => {
    expect(DOC_REGISTER_TREE_ALL).toEqual({ categoryId: null, goodsId: null });
  });

  it('so sánh theo cả Loại hàng lẫn Tên hàng', () => {
    expect(isSameTreeSelection({ categoryId: 1, goodsId: null }, { categoryId: 1, goodsId: null })).toBeTrue();
    expect(isSameTreeSelection({ categoryId: 1, goodsId: null }, { categoryId: 1, goodsId: 11 })).toBeFalse();
    expect(isSameTreeSelection({ categoryId: 1, goodsId: 11 }, { categoryId: 2, goodsId: 11 })).toBeFalse();
  });
});

describe('Nguồn combobox của màn', () => {
  const docTypes: DocRegisterOption[] = [
    { code: 'CTGD', name: 'Chứng thư giám định' },
    { code: 'PATTP', name: '  Phiếu an toàn thực phẩm  ' },
    { name: 'Thiếu mã' },
  ];

  it('đổi sang { value, label }: label ưu tiên label, rồi name, rồi code; bỏ dòng thiếu khóa', () => {
    const options = mapDocRegisterOptions(docTypes, (option) => option.code);

    expect(options).toEqual([
      { value: 'CTGD', label: 'Chứng thư giám định' },
      { value: 'PATTP', label: 'Phiếu an toàn thực phẩm' },
    ]);
    expect(mapDocRegisterOptions([{ id: 4, code: 'K1', name: 'Kho 1', label: 'K1 - Kho 1' }], (o) => o.id)).toEqual([
      { value: 4, label: 'K1 - Kho 1' },
    ]);
    expect(mapDocRegisterOptions([{ id: 5, code: 'K2' }], (o) => o.id)).toEqual([{ value: 5, label: 'K2' }]);
  });

  it('nguồn rỗng / null thì ra danh sách rỗng', () => {
    expect(mapDocRegisterOptions(null, (o) => o.id)).toEqual([]);
    expect(mapDocRegisterOptions(undefined, (o) => o.id)).toEqual([]);
  });

  it('Gói thầu: cắt khoảng trắng, bỏ ô trống và trùng', () => {
    expect(mapDocRegisterTextOptions([' Gói thầu 10 ', '', 'Gói thầu 10', 'Gói thầu 11'])).toEqual([
      { value: 'Gói thầu 10', label: 'Gói thầu 10' },
      { value: 'Gói thầu 11', label: 'Gói thầu 11' },
    ]);
    expect(mapDocRegisterTextOptions(null)).toEqual([]);
  });

  it('giá trị đã lưu mà danh mục không còn thì thêm vào ĐẦU danh sách để ô không trống', () => {
    const options = [{ value: 'CTGD', label: 'Chứng thư giám định' }];

    const result = withSavedOption(options, 'CU', 'Loại cũ đã ngừng dùng');

    expect(result).toEqual([{ value: 'CU', label: 'Loại cũ đã ngừng dùng' }, ...options]);
  });

  it('giá trị đã có trong danh sách, hoặc bản ghi không có giá trị, thì giữ nguyên danh sách', () => {
    const options = [{ value: 'CTGD', label: 'Chứng thư giám định' }];

    expect(withSavedOption(options, 'CTGD', 'Tên khác')).toBe(options);
    expect(withSavedOption(options, null, 'x')).toBe(options);
    expect(withSavedOption(options, undefined, 'x')).toBe(options);
  });

  it('giá trị đã lưu không có nhãn thì dùng chính giá trị làm nhãn', () => {
    expect(withSavedOption<number>([], 9, null)).toEqual([{ value: 9, label: '9' }]);
  });
});

describe('Tên hàng hóa cascade theo Loại hàng (md dòng 83)', () => {
  const goods = mapDocRegisterGoodsOptions([
    { id: 11, name: 'Gạo tẻ', parentId: 1 },
    { id: 12, name: 'Thóc tẻ', parentId: 1 },
    { id: 21, name: 'Muối ăn', parentId: 2 },
    { name: 'Thiếu id', parentId: 1 },
  ]);

  it('bỏ dòng thiếu id và giữ Loại hàng cha', () => {
    expect(goods).toEqual([
      { value: 11, label: 'Gạo tẻ', parentId: 1 },
      { value: 12, label: 'Thóc tẻ', parentId: 1 },
      { value: 21, label: 'Muối ăn', parentId: 2 },
    ]);
  });

  it('chỉ hiện Tên hàng thuộc Loại hàng đã chọn', () => {
    expect(goodsOfCategory(goods, 1)).toEqual([
      { value: 11, label: 'Gạo tẻ' },
      { value: 12, label: 'Thóc tẻ' },
    ]);
    expect(goodsOfCategory(goods, 2)).toEqual([{ value: 21, label: 'Muối ăn' }]);
  });

  it('chưa chọn Loại hàng thì rỗng — ô Tên hàng hóa đang khóa', () => {
    expect(goodsOfCategory(goods, null)).toEqual([]);
    expect(goodsOfCategory(goods, undefined)).toEqual([]);
  });

  it('Loại hàng không có Tên hàng nào thì rỗng', () => {
    expect(goodsOfCategory(goods, 99)).toEqual([]);
  });

  it('bản ghi cũ trỏ Tên hàng không còn trong danh mục: thêm đúng Tên hàng đã lưu, gắn Loại hàng của bản ghi', () => {
    const result = withSavedGoodsOption(goods, { goodsId: 77, goodsName: 'Hàng cũ', goodsCategoryId: 1 });

    expect(result[0]).toEqual({ value: 77, label: 'Hàng cũ', parentId: 1 });
    expect(goodsOfCategory(result, 1).map((option) => option.value)).toEqual([77, 11, 12]);
  });

  it('Tên hàng đã lưu còn trong danh mục hoặc bản ghi chưa có thì giữ nguyên', () => {
    expect(withSavedGoodsOption(goods, { goodsId: 11, goodsName: 'Gạo tẻ', goodsCategoryId: 1 })).toBe(goods);
    expect(withSavedGoodsOption(goods, undefined)).toBe(goods);
  });

  it('Tên hàng chỉ có CHỮ (nhập từ file): lựa chọn giá trị giả, treo dưới Loại hàng của bản ghi hoặc Loại hàng giả', () => {
    const underCategory = withSavedGoodsOption(goods, { goodsId: null, goodsName: 'Gạo lạ', goodsCategoryId: 1 });
    expect(goodsOfCategory(underCategory, 1)[0]).toEqual({ value: DOC_REGISTER_SAVED_TEXT_ID, label: 'Gạo lạ' });

    const underText = withSavedGoodsOption(goods, { goodsId: null, goodsName: 'Máy bơm', goodsCategoryId: null });
    expect(goodsOfCategory(underText, DOC_REGISTER_SAVED_TEXT_ID)).toEqual([
      { value: DOC_REGISTER_SAVED_TEXT_ID, label: 'Máy bơm' },
    ]);
  });
});

describe('Ngày ký hợp đồng tự điền theo Số hợp đồng (md dòng 75-76)', () => {
  const contracts: DocRegisterOption[] = [
    { code: 'HD01', name: 'HD01', date: '2026-05-21' },
    { code: 'HD02', name: 'HD02', date: null },
  ];

  it('mỗi số hợp đồng ứng với ngày ký của nó', () => {
    const dates = buildContractDateMap(contracts, undefined);

    expect(dates.get('HD01')).toBe('2026-05-21');
    expect(dates.get('HD02')).toBeNull();
    expect(dates.has('HD99')).toBeFalse();
  });

  it('hợp đồng của bản ghi đã lưu mà danh sách không còn thì lấy ngày ký đã lưu theo bản ghi', () => {
    const dates = buildContractDateMap(contracts, { contractNo: 'HD-CU', contractSignDate: '2025-01-02' });

    expect(dates.get('HD-CU')).toBe('2025-01-02');
  });

  it('hợp đồng còn trong danh sách thì ngày của danh sách thắng ngày lưu theo bản ghi', () => {
    const dates = buildContractDateMap(contracts, { contractNo: 'HD01', contractSignDate: '1999-01-01' });

    expect(dates.get('HD01')).toBe('2026-05-21');
  });
});

describe('Quyền Sửa / Xóa một dòng', () => {
  it('chỉ bản ghi Hiệu lực mới sửa/xóa được; Hết hiệu lực chỉ còn Xem (md dòng 59)', () => {
    expect(isDocRegisterEditable({ status: 1 })).toBeTrue();
    expect(isDocRegisterEditable({ status: 0 })).toBeFalse();
    expect(isDocRegisterEditable({ status: null })).toBeFalse();
    expect(isDocRegisterEditable(undefined)).toBeFalse();
  });
});

describe('Ô danh mục chỉ có CHỮ (bản ghi nhập từ file) — Xem/Sửa hiện đúng chữ đã lưu (md dòng 135)', () => {
  const options = [{ value: 'CTGD', label: 'Chứng thư giám định' }];

  it('khóa trống mà có chữ: thêm lựa chọn giá trị giả mang nhãn là chữ đã lưu, đứng đầu danh sách', () => {
    expect(withSavedTextOption(options, null, ' Phiếu lạ ', DOC_REGISTER_SAVED_TEXT_CODE)).toEqual([
      { value: DOC_REGISTER_SAVED_TEXT_CODE, label: 'Phiếu lạ' },
      ...options,
    ]);
  });

  it('có khóa hoặc không có chữ thì giữ nguyên danh sách', () => {
    expect(withSavedTextOption(options, 'CTGD', 'Phiếu lạ', DOC_REGISTER_SAVED_TEXT_CODE)).toBe(options);
    expect(withSavedTextOption(options, null, '  ', DOC_REGISTER_SAVED_TEXT_CODE)).toBe(options);
  });
});
