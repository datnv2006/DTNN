import type { QualityOption } from '../dto/quality-common.dto';
import type { WarehouseTreeNode } from '../services/quality-option.service';

/** Cấp node trong cây kho ứng với từng ô của form. */
export const WH_LEVEL = {
  BRANCH: 'BRANCH',
  SITE: 'SITE',
  BUILDING: 'BUILDING',
  COMPARTMENT: 'COMPARTMENT',
  LOT: 'LOT',
} as const;

/**
 * Cây kho đã phẳng hóa — tra cha/con bằng Map thay vì duyệt đệ quy mỗi lần đổi ô.
 *
 * Cả hai tab của màn Quy trình kiểm tra kho đều cần đúng một kiểu cascade (Điểm kho → Kho → Ngăn /
 * Lô) nên gom vào đây; để mỗi component tự duyệt cây là hai bản logic sớm muộn lệch nhau.
 */
export class WarehouseTreeIndex {
  private readonly nodes: WarehouseTreeNode[] = [];
  private readonly parentOf = new Map<number, number | null>();

  constructor(roots: WarehouseTreeNode[]) {
    const walk = (node: WarehouseTreeNode, parentId: number | null): void => {
      this.nodes.push(node);
      this.parentOf.set(node.id, parentId);
      for (const child of node.children ?? []) {
        walk(child, node.id);
      }
    };
    for (const root of roots ?? []) {
      walk(root, null);
    }
  }

  /** Các node của một cấp; truyền `parentId` để lấy con trực tiếp của một node. */
  optionsByLevel(level: string, parentId?: number | null): QualityOption<number>[] {
    return this.nodes
      .filter((node) => node.whLevel === level && (parentId == null || this.parentOf.get(node.id) === parentId))
      .map((node) => ({ value: node.id, label: node.name }));
  }

  /**
   * Cùng danh sách nhưng value là TÊN.
   *
   * Ngăn kho và Lô lưu vào cột chuỗi (`WAREHOUSE_CELL`/`WAREHOUSE_LOT`) nên option dùng chính tên
   * làm value — lưu id rồi hiển thị tên sẽ phải tra ngược cả cây mỗi lần mở biên bản.
   */
  nameOptionsByLevel(level: string, parentId?: number | null): QualityOption<string>[] {
    return this.optionsByLevel(level, parentId).map((option) => ({
      value: option.label,
      label: option.label,
    }));
  }

  /** Tên tổ tiên ở một cấp nhất định (VD Chi cục của một Kho); rỗng nếu không có. */
  ancestorName(nodeId?: number | null, level: string = WH_LEVEL.BRANCH): string {
    let current: number | null | undefined = nodeId;
    while (current != null) {
      const node = this.nodes.find((item) => item.id === current);
      if (node?.whLevel === level) {
        return node.name;
      }
      current = this.parentOf.get(current) ?? null;
    }
    return '';
  }

  /** Node cha trực tiếp — dùng khi cần dựng lại ô cấp trên từ giá trị đã lưu. */
  parentId(nodeId?: number | null): number | null {
    return nodeId == null ? null : (this.parentOf.get(nodeId) ?? null);
  }

  /**
   * Khóa của tổ tiên ở một cấp — bản trả về ID của {@link ancestorName}.
   *
   * Cần khi bản ghi chỉ lưu nút LÁ (Sổ theo dõi bảo quản lưu đúng `WAREHOUSE_ID` của Lô/Ngăn) mà
   * form lại có 3 ô Điểm kho → Kho → Lô/Ngăn: mở bản ghi cũ phải dựng lại 2 ô trên từ nút lá.
   */
  ancestorId(nodeId?: number | null, level: string = WH_LEVEL.BRANCH): number | null {
    let current: number | null | undefined = nodeId;
    while (current != null) {
      const node = this.nodes.find((item) => item.id === current);
      if (node?.whLevel === level) {
        return node.id;
      }
      current = this.parentOf.get(current) ?? null;
    }
    return null;
  }

  /**
   * MỌI nút Ngăn/Lô nằm dưới một Kho, ở bất kỳ độ sâu nào.
   *
   * Khác {@link optionsByLevel}: cây khai Lô là con của Ngăn ở một số điểm kho và là con trực tiếp
   * của Kho ở nơi khác, nên lọc theo "con trực tiếp" sẽ bỏ mất một nửa. Ô "Lô/Ngăn" của sổ bảo
   * quản là MỘT select gộp cả hai cấp (đặc tả: "1 ô select gộp thay 2 ô Lô + Ngăn") nên cần đúng
   * tập này.
   */
  binOptionsUnder(buildingId?: number | null): QualityOption<number>[] {
    if (buildingId == null) {
      return [];
    }
    return this.nodes
      .filter(
        (node) =>
          (node.whLevel === WH_LEVEL.COMPARTMENT || node.whLevel === WH_LEVEL.LOT) &&
          this.isDescendantOf(node.id, buildingId),
      )
      .map((node) => ({ value: node.id, label: node.name }));
  }

  /** Cấp (`WH_LEVEL`) của một nút; không thấy nút → chuỗi rỗng. */
  levelOf(nodeId?: number | null): string {
    return this.nodes.find((node) => node.id === nodeId)?.whLevel ?? '';
  }

  /** Tên của một nút — để hiển thị lại giá trị đã lưu mà không phải tra cả cây ở component. */
  nameOf(nodeId?: number | null): string {
    return this.nodes.find((node) => node.id === nodeId)?.name ?? '';
  }

  private isDescendantOf(nodeId: number, ancestorId: number): boolean {
    let current: number | null | undefined = this.parentOf.get(nodeId);
    while (current != null) {
      if (current === ancestorId) {
        return true;
      }
      current = this.parentOf.get(current) ?? null;
    }
    return false;
  }
}
