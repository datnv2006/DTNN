import type { WarehouseTreeNode } from '../../shared/services/quality-option.service';
import { preservationBookOrgHeader } from './preservation-book.const';
import { buildLocationTree, expandPathTo, findLocationNode, locationPath } from './preservation-location.util';

const node = (
  id: number,
  whLevel: WarehouseTreeNode['whLevel'],
  name: string,
  children: WarehouseTreeNode[] = [],
): WarehouseTreeNode => ({ id, code: `C${id}`, name, whLevel, parentId: null, children });

/** Cục → Chi cục → Điểm kho → Nhà kho → (Ngăn có lô / Ngăn chưa chia lô). */
const roots = (): WarehouseTreeNode[] => [
  node(1, 'DEPT', 'Cục DTNN', [
    node(10, 'BRANCH', 'Chi cục KV III', [
      node(20, 'SITE', 'Điểm kho Cống Vực', [
        node(30, 'BUILDING', 'Nhà kho A3', [
          node(40, 'COMPARTMENT', 'Ngăn A3/1', [node(50, 'LOT', 'Lô 1')]),
          node(41, 'COMPARTMENT', 'Ngăn A3/2'),
        ]),
      ]),
    ]),
  ]),
];

describe('Cây "Đơn vị / vị trí lưu kho" (Sổ bảo quản, đặc tả 01/10)', () => {
  it('bỏ cấp Cục, bắt đầu từ Chi cục', () => {
    const tree = buildLocationTree(roots());

    expect(tree.map((item) => item.label)).toEqual(['Chi cục KV III']);
  });

  it('chỉ chọn được Lô và Ngăn chưa chia lô; Chi cục / Điểm kho / Nhà kho / Ngăn đã chia lô thì không', () => {
    const tree = buildLocationTree(roots());
    const selectable = (id: number) => findLocationNode(tree, id)?.selectable;

    expect(selectable(10)).toBeFalse();
    expect(selectable(20)).toBeFalse();
    expect(selectable(30)).toBeFalse();
    expect(selectable(40)).toBeFalse();
    expect(selectable(50)).toBeTrue();
    expect(selectable(41)).toBeTrue();
  });

  it('nút cha mang class để bấm vào là bung (component bắt theo class này)', () => {
    const tree = buildLocationTree(roots());

    expect(findLocationNode(tree, 30)?.styleClass).toBe('preservation-location-group');
    expect(findLocationNode(tree, 50)?.styleClass).toBeUndefined();
  });

  it('mở sổ cũ: mở sẵn đường tới nút đã lưu, nhánh khác giữ đóng', () => {
    const tree = buildLocationTree(roots());

    expect(expandPathTo(tree, 50)).toBeTrue();
    expect(findLocationNode(tree, 10)?.expanded).toBeTrue();
    expect(findLocationNode(tree, 40)?.expanded).toBeTrue();
    expect(findLocationNode(tree, 41)?.expanded).toBeFalsy();
  });

  it('id không có trên cây: không tìm thấy, không mở gì', () => {
    const tree = buildLocationTree(roots());

    expect(findLocationNode(tree, 999)).toBeNull();
    expect(expandPathTo(tree, 999)).toBeFalse();
    expect(findLocationNode(tree, 10)?.expanded).toBeFalsy();
  });

  it('cây rỗng / null: trả mảng rỗng', () => {
    expect(buildLocationTree(null)).toEqual([]);
  });
});

describe('Header trang bìa bản in M05-HD', () => {
  it('tên đã có "Chi cục" thì chỉ viết hoa', () => {
    expect(preservationBookOrgHeader('Chi cục Dự trữ Nhà nước khu vực III')).toBe('CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC III');
  });

  it('tên chỉ có "Khu vực …" thì ghép tiền tố', () => {
    expect(preservationBookOrgHeader('Khu vực III')).toBe('CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC III');
  });

  it('chưa có Chi cục thì để chỗ trống như mẫu giấy', () => {
    expect(preservationBookOrgHeader(null)).toBe('CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC ……');
  });
});

describe('Ô "Đơn vị / vị trí lưu kho" — chuỗi hiển thị (So-bao-quan.md dòng 95; tester TC_QLCL_STDBQ_0127)', () => {
  it('đã chọn Lô: "Điểm kho / Nhà kho / Ngăn / Lô" (bỏ cấp Chi cục)', () => {
    expect(locationPath(buildLocationTree(roots()), 50)).toBe('Điểm kho Cống Vực / Nhà kho A3 / Ngăn A3/1 / Lô 1');
  });

  it('Ngăn chưa chia lô: dừng ở cấp Ngăn; chưa chọn hoặc nút không có trên cây: chuỗi rỗng', () => {
    const tree = buildLocationTree(roots());
    expect(locationPath(tree, 41)).toBe('Điểm kho Cống Vực / Nhà kho A3 / Ngăn A3/2');
    expect(locationPath(tree, null)).toBe('');
    expect(locationPath(tree, 999)).toBe('');
  });
});
