import type { TreeNode } from 'primeng/api';
import {
  buildGoodsTree,
  goodsSelectionLabel,
  goodsSelectionTooltip,
  linkParents,
  representativeNodes,
  selectedGoodsIds,
} from './stock-inventory.util';

/** §5.4 — quy tắc nhãn ô chọn cây hàng hóa, đúng 3 ví dụ của tài liệu. */
describe('stock-inventory.util', () => {
  const roots = linkParents(
    buildGoodsTree([
      {
        id: 1,
        code: '01',
        name: 'Lương thực',
        goodsList: [
          { id: 11, code: '0101', name: 'Thóc tẻ', children: [{ id: 111, code: '010101', name: 'Thóc tẻ - Hạt ngắn' }] },
          { id: 12, code: '0102', name: 'Gạo tẻ' },
        ],
      },
      { id: 2, code: '02', name: 'Muối trắng', goodsList: [{ id: 21, code: '0201', name: 'Muối hạt' }] },
    ]),
  );
  const [food, salt] = roots;
  const paddy = food.children![0];
  const paddyShort = paddy.children![0];
  const rice = food.children![1];
  const saltGrain = salt.children![0];

  const label = (selection: TreeNode<number | null>[]) => goodsSelectionLabel(representativeNodes(roots, selection));

  it('một mục → đường dẫn đầy đủ', () => {
    expect(label([paddyShort])).toBe('Lương thực / Thóc tẻ / Thóc tẻ - Hạt ngắn');
  });

  it('trọn hai loại hàng → chỉ nêu node cha', () => {
    expect(label([food, paddy, paddyShort, rice, salt, saltGrain])).toBe('Lương thực, Muối trắng');
  });

  it('trọn Muối trắng, bỏ một mặt hàng của Lương thực → nêu từng node con được tick', () => {
    expect(label([rice, salt, saltGrain])).toBe('Gạo tẻ, Muối trắng');
  });

  it('tooltip mỗi mục một dòng; chưa chọn thì rỗng', () => {
    expect(goodsSelectionTooltip(representativeNodes(roots, [rice, salt, saltGrain]))).toBe(
      'Lương thực / Gạo tẻ\nMuối trắng',
    );
    expect(goodsSelectionTooltip(representativeNodes(roots, []))).toBe('');
  });

  it('GOODS_ID chỉ lấy từ node mặt hàng, bỏ node loại hàng', () => {
    expect(selectedGoodsIds([food, paddy, paddyShort, rice])).toEqual([11, 111, 12]);
    expect(selectedGoodsIds(null)).toEqual([]);
  });
});
