import { buildLocationTree, type LocationNode } from '../../preservation-book/constants/preservation-location.util';
import type { WarehouseTreeNode } from '../../shared/services/quality-option.service';
import { WH_LEVEL } from '../../shared/utils/warehouse-tree.util';

/**
 * Class panel của ô cây "Đơn vị/vị trí lưu kho". Dùng chung tên với Sổ theo dõi bảo quản để ăn style toàn cục sẵn có
 * (`styles.scss`: con trỏ tay trên nút cha) — hai màn không bao giờ mở cùng lúc.
 */
export const WARRANTY_LOCATION_PANEL_CLASS = 'preservation-location-panel';

/** Class gắn trên nút cha không chọn được (Chi cục) — khớp style toàn cục của `WARRANTY_LOCATION_PANEL_CLASS`. */
const GROUP_CLASS = 'preservation-location-group';

/** Cấp chọn được — bao-hanh-vt-tb.md (23/10): "Chọn nút cấp nào thì điền đến cấp đó". Chi cục chỉ để bung. */
const PICKABLE_LEVELS: ReadonlySet<string> = new Set([
  WH_LEVEL.SITE,
  WH_LEVEL.BUILDING,
  WH_LEVEL.COMPARTMENT,
  WH_LEVEL.LOT,
]);

/** 4 cấp của ô cây, tách theo nút đã chọn — cấp dưới nút đó để trống. */
export interface WarrantyLocation {
  siteId: number | null;
  buildingId: number | null;
  compartmentId: number | null;
  lotId: number | null;
}

/**
 * Cây "Đơn vị/vị trí lưu kho" của hồ sơ bảo hành (bao-hanh-vt-tb.md, anh Tú 23/10): Chi cục → Điểm kho → Nhà kho →
 * Ngăn → Lô, chọn 1 nút. Dựng trên `buildLocationTree` của Sổ theo dõi bảo quản, chỉ khác cấp chọn được (Sổ bảo quản
 * chỉ cho chọn nút lá).
 */
export function buildWarrantyLocationTree(roots: WarehouseTreeNode[] | null | undefined): LocationNode[] {
  const nodes = buildLocationTree(roots);
  for (const node of nodes) {
    markSelectable(node);
  }
  return nodes;
}

function markSelectable(node: LocationNode): void {
  const selectable = PICKABLE_LEVELS.has(node.data?.level ?? '');
  node.selectable = selectable;
  node.styleClass = selectable ? undefined : GROUP_CLASS;
  for (const child of node.children ?? []) {
    markSelectable(child);
  }
}

/** Chuỗi nút từ gốc cây tới nút có `id` kho; rỗng nếu không thấy. */
function locationTrail(nodes: LocationNode[], id: number | null | undefined): LocationNode[] {
  if (id == null) {
    return [];
  }
  for (const node of nodes) {
    if (node.data?.id === id) {
      return [node];
    }
    const rest = locationTrail(node.children ?? [], id);
    if (rest.length > 0) {
      return [node, ...rest];
    }
  }
  return [];
}

/** Tách nút đã chọn thành 4 cấp theo đường đi trên cây. Không thấy nút → cả 4 trống. */
export function warrantyLocationOf(nodes: LocationNode[], id: number | null | undefined): WarrantyLocation {
  const idAt = (trail: LocationNode[], level: string): number | null =>
    trail.find((node) => node.data?.level === level)?.data?.id ?? null;
  const trail = locationTrail(nodes, id);
  return {
    siteId: idAt(trail, WH_LEVEL.SITE),
    buildingId: idAt(trail, WH_LEVEL.BUILDING),
    compartmentId: idAt(trail, WH_LEVEL.COMPARTMENT),
    lotId: idAt(trail, WH_LEVEL.LOT),
  };
}

/**
 * Nhãn trên ô sau khi chọn: Điểm kho / Nhà kho / Ngăn / Lô ghép bằng " / ", bỏ Chi cục — như prototype
 * (`kho-tree-select.js`); nút cây vẫn mang tên ngắn vì panel đã thụt lề theo cấp.
 */
export function warrantyLocationPath(nodes: LocationNode[], id: number | null | undefined): string {
  return locationTrail(nodes, id)
    .filter((node) => node.data?.level !== WH_LEVEL.BRANCH)
    .map((node) => node.label)
    .filter(Boolean)
    .join(' / ');
}

/**
 * Bấm vào TÊN nút cha (Chi cục) thì bung/thu cấp con: PrimeNG bỏ qua cú bấm vào nút `selectable: false`, nên bắt ở mức
 * document rồi bấm hộ nút mũi tên. Chỉ áp cho panel của ô cây này.
 */
export function toggleWarrantyLocationParent(event: MouseEvent): void {
  const target = event.target as HTMLElement | null;
  if (!target?.closest?.(`.${WARRANTY_LOCATION_PANEL_CLASS}`)) {
    return;
  }
  const content = target.closest('.p-tree-node-content');
  if (!content || content.classList.contains('p-tree-node-selectable')) {
    return;
  }
  // Bấm thẳng vào mũi tên thì PrimeNG đã tự xử lý.
  if (target.closest('[data-pc-section="nodetogglebutton"]')) {
    return;
  }
  content.querySelector<HTMLElement>('[data-pc-section="nodetogglebutton"]')?.click();
}
