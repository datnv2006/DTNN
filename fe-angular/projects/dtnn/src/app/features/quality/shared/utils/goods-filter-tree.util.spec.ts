import type { GoodsCategoryTreeNode, GoodsTreeNode } from '../../../category/goods/dto/goods.dto';
import {
  ancestorKeys,
  buildGoodsFilterTree,
  filterGoodsTree,
  findGoodsNode,
  isLeafGoods,
  leafGoodsIds,
  normalizeSearchText,
} from './goods-filter-tree.util';

const goods = (id: number, name: string, children: GoodsTreeNode[] = [], status = 1): GoodsTreeNode => ({
  id,
  code: `H${id}`,
  name,
  status,
  manageSerial: 0,
  parentId: null,
  children,
});

const category = (id: number, name: string, goodsList: GoodsTreeNode[], status = 1): GoodsCategoryTreeNode => ({
  id,
  code: `LH${id}`,
  name,
  status,
  goodsList,
});

/** Lương thực → Gạo (cha) → Gạo tẻ, Gạo nếp (lá) ; Thóc (lá) | Muối → Muối iốt (lá). */
const sample = (): GoodsCategoryTreeNode[] => [
  category(1, 'Lương thực', [
    goods(10, 'Gạo', [goods(11, 'Gạo tẻ'), goods(12, 'Gạo nếp')]),
    goods(13, 'Thóc'),
  ]),
  category(2, 'Muối', [goods(20, 'Muối iốt')]),
];

describe('goods-filter-tree.util', () => {
  describe('buildGoodsFilterTree', () => {
    it('gốc là Loại hàng, các cấp con là Tên hàng nhiều cấp', () => {
      const tree = buildGoodsFilterTree(sample());

      expect(tree.map((n) => n.name)).toEqual(['Lương thực', 'Muối']);
      expect(tree[0].kind).toBe('category');
      expect(tree[0].children.map((n) => n.name)).toEqual(['Gạo', 'Thóc']);
      expect(tree[0].children[0].children.map((n) => n.name)).toEqual(['Gạo tẻ', 'Gạo nếp']);
      expect(tree[0].children[0].children[0].kind).toBe('goods');
    });

    it('chỉ lấy bản ghi Hiệu lực: bỏ loại hàng và tên hàng ngừng dùng cùng nhánh con', () => {
      const data = sample();
      data[0].goodsList[0].children[1].status = 0; // Gạo nếp ngừng dùng
      data[1].status = 0; // loại hàng Muối ngừng dùng

      const tree = buildGoodsFilterTree(data);

      expect(tree.map((n) => n.name)).toEqual(['Lương thực']);
      expect(tree[0].children[0].children.map((n) => n.name)).toEqual(['Gạo tẻ']);
    });

    it('khoá node tách loại hàng và mặt hàng trùng id, node mang Loại hàng gốc của nó', () => {
      const tree = buildGoodsFilterTree([category(5, 'Lương thực', [goods(5, 'Gạo')])]);

      expect(tree[0].key).toBe('C:5');
      expect(tree[0].children[0].key).toBe('G:5');
      expect(tree[0].children[0].categoryId).toBe(5);
      expect(tree[0].children[0].categoryName).toBe('Lương thực');
    });

    it('dữ liệu rỗng/null không làm vỡ', () => {
      expect(buildGoodsFilterTree(null)).toEqual([]);
      expect(buildGoodsFilterTree(undefined)).toEqual([]);
    });
  });

  describe('lá và tập mặt hàng của node', () => {
    const tree = buildGoodsFilterTree(sample());

    it('chỉ tên hàng không còn con mới là lá; loại hàng và hàng cha thì không', () => {
      expect(isLeafGoods(tree[0])).toBeFalse(); // loại hàng
      expect(isLeafGoods(tree[0].children[0])).toBeFalse(); // Gạo còn con
      expect(isLeafGoods(tree[0].children[0].children[0])).toBeTrue(); // Gạo tẻ
      expect(isLeafGoods(tree[0].children[1])).toBeTrue(); // Thóc
      expect(isLeafGoods(null)).toBeFalse();
    });

    it('node lá lọc đúng 1 mặt hàng', () => {
      expect(leafGoodsIds(tree[0].children[1])).toEqual([13]);
    });

    it('node cha gộp mọi lá con ở mọi cấp (loại hàng gộp toàn bộ lá của nó)', () => {
      expect(leafGoodsIds(tree[0].children[0])).toEqual([11, 12]);
      expect(leafGoodsIds(tree[0])).toEqual([11, 12, 13]);
    });

    it('loại hàng chưa khai hàng nào trả rỗng — backend hiểu là không có dòng', () => {
      expect(leafGoodsIds(buildGoodsFilterTree([category(9, 'Trống', [])])[0])).toEqual([]);
      expect(leafGoodsIds(null)).toEqual([]);
    });
  });

  describe('normalizeSearchText', () => {
    it('bỏ dấu, đ -> d, không phân biệt hoa thường, cắt khoảng trắng đầu cuối', () => {
      expect(normalizeSearchText('  Lương Thực ')).toBe('luong thuc');
      expect(normalizeSearchText('Đường')).toBe('duong');
      expect(normalizeSearchText(null)).toBe('');
    });
  });

  describe('filterGoodsTree', () => {
    const tree = buildGoodsFilterTree(sample());

    it('từ khoá trống: giữ nguyên cây và không mở nhánh nào', () => {
      const result = filterGoodsTree(tree, '   ');

      expect(result.nodes).toEqual(tree);
      expect(result.expandedKeys.size).toBe(0);
    });

    it('gõ không dấu vẫn khớp tên có dấu; chỉ giữ nhánh dẫn tới chỗ khớp và tự mở các tổ tiên', () => {
      const result = filterGoodsTree(tree, 'gao nep');

      expect(result.nodes.map((n) => n.name)).toEqual(['Lương thực']);
      expect(result.nodes[0].children.map((n) => n.name)).toEqual(['Gạo']);
      expect(result.nodes[0].children[0].children.map((n) => n.name)).toEqual(['Gạo nếp']);
      expect([...result.expandedKeys].sort()).toEqual(['C:1', 'G:10']);
    });

    it('node khớp giữ nguyên cả nhánh con để chọn tiếp xuống được', () => {
      const result = filterGoodsTree(tree, 'gao');

      const rice = result.nodes[0].children.find((n) => n.name === 'Gạo');
      expect(rice?.children.map((n) => n.name)).toEqual(['Gạo tẻ', 'Gạo nếp']);
    });

    it('khớp theo MÃ hàng cũng được', () => {
      const result = filterGoodsTree(tree, 'h20');

      expect(result.nodes.map((n) => n.name)).toEqual(['Muối']);
      expect(result.nodes[0].children.map((n) => n.name)).toEqual(['Muối iốt']);
    });

    it('không khớp: rỗng để màn hiện "Không tìm thấy loại hàng / tên hàng phù hợp."', () => {
      const result = filterGoodsTree(tree, 'zzz');

      expect(result.nodes).toEqual([]);
      expect(result.expandedKeys.size).toBe(0);
    });
  });

  describe('findGoodsNode', () => {
    const tree = buildGoodsFilterTree(sample());

    it('tìm theo khoá ở mọi cấp, không thấy hoặc khoá rỗng trả null', () => {
      expect(findGoodsNode(tree, 'G:12')?.name).toBe('Gạo nếp');
      expect(findGoodsNode(tree, 'C:2')?.name).toBe('Muối');
      expect(findGoodsNode(tree, 'G:999')).toBeNull();
      expect(findGoodsNode(tree, null)).toBeNull();
    });
  });

  describe('ancestorKeys', () => {
    const tree = buildGoodsFilterTree(sample());

    it('trả các node cha từ gốc xuống (không gồm chính node); node gốc, không thấy, khoá rỗng trả rỗng', () => {
      expect(ancestorKeys(tree, 'G:11')).toEqual(['C:1', 'G:10']);
      expect(ancestorKeys(tree, 'G:13')).toEqual(['C:1']);
      expect(ancestorKeys(tree, 'C:2')).toEqual([]);
      expect(ancestorKeys(tree, 'G:999')).toEqual([]);
      expect(ancestorKeys(tree, null)).toEqual([]);
    });
  });
});
