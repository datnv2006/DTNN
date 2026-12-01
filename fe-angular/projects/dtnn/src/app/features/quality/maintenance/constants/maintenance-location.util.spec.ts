import { findLocationNode } from '../../preservation-book/constants/preservation-location.util';
import type { WarehouseTreeNode } from '../../shared/services/quality-option.service';
import { buildWarrantyLocationTree, warrantyLocationOf, warrantyLocationPath } from './maintenance-location.util';

const node = (
  id: number,
  whLevel: WarehouseTreeNode['whLevel'],
  name: string,
  children: WarehouseTreeNode[] = [],
): WarehouseTreeNode => ({ id, code: `C${id}`, name, whLevel, parentId: null, children });

/** Cục → Chi cục → Điểm kho → Nhà kho → (Ngăn có lô / Ngăn chưa chia lô). */
const roots = (): WarehouseTreeNode[] => [
  node(1, 'DEPT', 'Cục DTNN', [
    node(10, 'BRANCH', 'Chi cục KV I', [
      node(20, 'SITE', 'Điểm kho Phúc Lý', [
        node(30, 'BUILDING', 'Nhà kho A2', [
          node(40, 'COMPARTMENT', 'Ngăn 113', [node(50, 'LOT', 'Lô 01')]),
          node(41, 'COMPARTMENT', 'Ngăn 114'),
        ]),
      ]),
    ]),
  ]),
];

describe('Cây "Đơn vị/vị trí lưu kho" của hồ sơ bảo hành (bao-hanh-vt-tb.md 23/10)', () => {
  it('bắt đầu từ Chi cục; Chi cục chỉ để bung, mọi cấp Điểm kho → Lô đều chọn được', () => {
    const tree = buildWarrantyLocationTree(roots());
    const selectable = (id: number) => findLocationNode(tree, id)?.selectable;

    expect(tree.map((item) => item.label)).toEqual(['Chi cục KV I']);
    expect(selectable(10)).toBeFalse();
    expect([20, 30, 40, 41, 50].map(selectable)).toEqual([true, true, true, true, true]);
    expect(findLocationNode(tree, 10)?.styleClass).toBe('preservation-location-group');
  });

  it('chọn Lô → điền đủ 4 cấp', () => {
    const tree = buildWarrantyLocationTree(roots());

    expect(warrantyLocationOf(tree, 50)).toEqual({ siteId: 20, buildingId: 30, compartmentId: 40, lotId: 50 });
  });

  it('chọn nút cấp nào thì điền đến cấp đó, cấp dưới trống', () => {
    const tree = buildWarrantyLocationTree(roots());

    expect(warrantyLocationOf(tree, 30)).toEqual({ siteId: 20, buildingId: 30, compartmentId: null, lotId: null });
    expect(warrantyLocationOf(tree, 41)).toEqual({ siteId: 20, buildingId: 30, compartmentId: 41, lotId: null });
  });

  it('không thấy nút (hoặc chưa chọn) → 4 cấp trống', () => {
    const tree = buildWarrantyLocationTree(roots());
    const empty = { siteId: null, buildingId: null, compartmentId: null, lotId: null };

    expect(warrantyLocationOf(tree, 999)).toEqual(empty);
    expect(warrantyLocationOf(tree, null)).toEqual(empty);
  });

  it('nhãn ô = đường dẫn Điểm kho / Nhà kho / Ngăn / Lô, bỏ Chi cục', () => {
    const tree = buildWarrantyLocationTree(roots());

    expect(warrantyLocationPath(tree, 50)).toBe('Điểm kho Phúc Lý / Nhà kho A2 / Ngăn 113 / Lô 01');
    expect(warrantyLocationPath(tree, 20)).toBe('Điểm kho Phúc Lý');
    expect(warrantyLocationPath(tree, null)).toBe('');
  });
});
