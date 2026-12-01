import type { WarehouseTreeNode } from '../services/quality-option.service';
import { WH_LEVEL, WarehouseTreeIndex } from './warehouse-tree.util';

/**
 * Cây mẫu bám đúng cách danh mục kho khai thật: cùng một Kho có thể vừa có Ngăn (mà Lô là con của
 * Ngăn) vừa có Lô treo trực tiếp. Ô "Lô/Ngăn" của Sổ theo dõi bảo quản là MỘT select gộp cả hai
 * cấp nên phải lấy đủ cả hai nhánh.
 */
const node = (
  id: number,
  name: string,
  whLevel: WarehouseTreeNode['whLevel'],
  children: WarehouseTreeNode[] = [],
): WarehouseTreeNode => ({ id, code: `W${id}`, name, whLevel, parentId: null, children });

const tree = () =>
  new WarehouseTreeIndex([
    node(1, 'Tổng cục', 'DEPT', [
      node(2, 'Chi cục KV Hà Nội', 'BRANCH', [
        node(20, 'Điểm kho Phúc Lý', 'SITE', [
          node(30, 'Nhà kho A2', 'BUILDING', [
            node(40, 'Ngăn 113', 'COMPARTMENT', [node(50, 'Lô 02-1', 'LOT')]),
            node(41, 'Lô 03', 'LOT'),
          ]),
          node(31, 'Nhà kho A3', 'BUILDING', [node(42, 'Ngăn 201', 'COMPARTMENT')]),
        ]),
      ]),
    ]),
  ]);

describe('WarehouseTreeIndex', () => {
  it('binOptionsUnder lấy MỌI Ngăn/Lô dưới một Kho, kể cả Lô nằm sâu trong Ngăn', () => {
    expect(tree().binOptionsUnder(30)).toEqual([
      { value: 40, label: 'Ngăn 113' },
      { value: 50, label: 'Lô 02-1' },
      { value: 41, label: 'Lô 03' },
    ]);
  });

  it('binOptionsUnder KHÔNG lẫn ngăn của kho khác', () => {
    expect(tree().binOptionsUnder(31)).toEqual([{ value: 42, label: 'Ngăn 201' }]);
  });

  it('binOptionsUnder chưa chọn kho thì trả rỗng', () => {
    expect(tree().binOptionsUnder(null)).toEqual([]);
  });

  it('ancestorId dựng lại được ô Kho và Điểm kho từ nút LÁ đã lưu', () => {
    const index = tree();

    // Sổ chỉ lưu warehouseId = 50 (Lô 02-1 nằm trong Ngăn 113).
    expect(index.ancestorId(50, WH_LEVEL.BUILDING)).toBe(30);
    expect(index.ancestorId(50, WH_LEVEL.SITE)).toBe(20);
    expect(index.ancestorId(50, WH_LEVEL.BRANCH)).toBe(2);
  });

  it('ancestorId trả null khi không có tổ tiên ở cấp đó hoặc không truyền nút', () => {
    const index = tree();

    expect(index.ancestorId(20, WH_LEVEL.BUILDING)).toBeNull();
    expect(index.ancestorId(null, WH_LEVEL.SITE)).toBeNull();
  });

  it('ancestorName lấy đúng tên Chi cục để in lên bản M05-HD', () => {
    expect(tree().ancestorName(50, WH_LEVEL.BRANCH)).toBe('Chi cục KV Hà Nội');
  });

  it('nameOf trả tên nút, nút lạ thì rỗng', () => {
    const index = tree();

    expect(index.nameOf(40)).toBe('Ngăn 113');
    expect(index.nameOf(999)).toBe('');
    expect(index.nameOf(null)).toBe('');
  });

  it('optionsByLevel vẫn chỉ lấy CON TRỰC TIẾP — hành vi cũ của màn Quy trình kiểm tra kho', () => {
    expect(tree().optionsByLevel(WH_LEVEL.BUILDING, 20)).toEqual([
      { value: 30, label: 'Nhà kho A2' },
      { value: 31, label: 'Nhà kho A3' },
    ]);
    expect(tree().optionsByLevel(WH_LEVEL.LOT, 30)).toEqual([{ value: 41, label: 'Lô 03' }]);
  });
});
