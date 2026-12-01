import {
  buildLocationTree,
  findLocationNode,
  type LocationNode,
} from '@features/quality/preservation-book/constants/preservation-location.util';
import { WAREHOUSE_LEVEL } from '../constants/storage.const';

/**
 * Class panel của cây vị trí. Dùng chung tên với Sổ theo dõi bảo quản để ăn style toàn cục sẵn có
 * (`styles.scss`: con trỏ tay trên nút cha) — các màn này không bao giờ mở cùng lúc.
 */
export const STORAGE_LOCATION_PANEL_CLASS = 'preservation-location-panel';

/** Class gắn trên nút cha (không chọn được) — khớp style toàn cục của `STORAGE_LOCATION_PANEL_CLASS`. */
const GROUP_CLASS = 'preservation-location-group';

/**
 * Cây "Đơn vị / vị trí lưu kho" của Lưu kho (Thẻ kho, Thẻ kiểm kê — the-kho.md / the-kiem-ke.md):
 * Điểm kho → Nhà kho → Ngăn → Lô.
 *
 * Dựng trên `buildLocationTree` của Sổ theo dõi bảo quản, chỉ khác 2 điểm:
 * - **Chọn được Ngăn lẫn Lô** — Lô không bắt buộc (Thẻ kho: bỏ trống thì Số phiếu liệt kê mọi phiếu của ngăn;
 *   Thẻ kiểm kê: kiểm kê cả ngăn). Sổ bảo quản chỉ cho chọn nút lá. Chi cục / Điểm kho / Nhà kho chỉ để bung.
 * - **Khóa theo Điểm kho của người đăng nhập** (`siteId`): cây chỉ còn đúng nhánh Điểm kho đó. Không có
 *   `siteId` (hoặc không thấy trên cây) thì giữ cây đủ — cây kho vốn đã lọc theo phân quyền dữ liệu.
 */
export function buildStorageLocationTree(
  roots: Parameters<typeof buildLocationTree>[0],
  siteId: number | null,
): LocationNode[] {
  const all = buildLocationTree(roots);
  const site = findLocationNode(all, siteId);
  const scope = site ? [site] : all;
  for (const node of scope) {
    markSelectable(node);
  }
  return scope;
}

function markSelectable(node: LocationNode): void {
  const level = node.data?.level;
  const selectable = level === WAREHOUSE_LEVEL.COMPARTMENT || level === WAREHOUSE_LEVEL.LOT;
  node.selectable = selectable;
  node.styleClass = selectable ? undefined : GROUP_CLASS;
  for (const child of node.children ?? []) {
    markSelectable(child);
  }
}

/**
 * Nhãn hiện trên Ô sau khi chọn: đường dẫn Điểm kho / Nhà kho / Ngăn / Lô ghép bằng " / ", bỏ Chi cục — đúng prototype
 * (`kho-tree-select.js`, `duongDanCua`, khóa `['diemKho','nhaKho','ngan','lo']`). Chỉ để cho ô giá trị: nút cây vẫn mang
 * tên ngắn vì panel đã thể hiện cấp bậc bằng thụt lề. Không có nút khớp thì trả chuỗi rỗng.
 */
export function locationPathLabel(nodes: LocationNode[], id: number | null | undefined): string {
  return locationTrail(nodes, id)
    .filter((node) => node.data?.level !== WAREHOUSE_LEVEL.BRANCH)
    .map((node) => node.label)
    .filter(Boolean)
    .join(' / ');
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

/**
 * Quy tắc chọn của prototype (`kho-tree-select.js`, `chon()`): nút ở MỌI cấp đều chọn được; bấm nút CHA thì nhận nút đó
 * làm giá trị, sổ cấp con và GIỮ panel mở; chỉ bấm nút LÁ (không có con) mới đóng panel.
 *
 * PrimeNG TreeSelect (chế độ đơn) đóng panel sau MỌI lần chọn và `cmm-treeselect` không lộ API để chặn. Vì vậy:
 * - nút LÁ để `selectable: true` — PrimeNG chọn và đóng panel đúng ý;
 * - nút CHA để `selectable: false` — PrimeNG bỏ qua cú bấm (không chọn, không đóng), phần chọn do {@link pickedLocationParent}
 *   làm thay (gắn vào `document:click` của component).
 * Làm ở đây thay vì sửa `buildStorageLocationTree` vì Sổ theo dõi bảo quản dùng chung phần dựng cây gốc.
 */
export function applyLocationSelectRule(nodes: LocationNode[]): LocationNode[] {
  for (const node of nodes) {
    const isParent = (node.children?.length ?? 0) > 0;
    node.selectable = !isParent;
    node.styleClass = isParent ? GROUP_CLASS : undefined;
    applyLocationSelectRule(node.children ?? []);
  }
  return nodes;
}

/**
 * Xử lý cú bấm vào TÊN một nút cha trong panel: trả nút đó để component nhận làm giá trị, và bung cấp con nếu đang
 * thu (bấm hộ nút mũi tên để PrimeNG tự cập nhật giao diện). Không phải cú bấm vào nút cha của cây này thì trả `null`.
 * Nút cha đã bung thì giữ nguyên — như prototype, bấm nút cha chỉ sổ ra chứ không thu lại (thu bằng mũi tên).
 */
export function pickedLocationParent(event: MouseEvent, nodes: LocationNode[]): LocationNode | null {
  const target = event.target as HTMLElement | null;
  if (!target?.closest?.(`.${STORAGE_LOCATION_PANEL_CLASS}`)) {
    return null;
  }
  // Bấm thẳng vào mũi tên thì PrimeNG đã tự xử lý, không phải cú chọn.
  if (target.closest('[data-pc-section="nodetogglebutton"]')) {
    return null;
  }
  const content = target.closest<HTMLElement>('.p-tree-node-content');
  if (!content || content.classList.contains('p-tree-node-selectable')) {
    return null;
  }
  // `key` của nút = id kho (`buildLocationTree`), PrimeNG gắn vào `data-id` của thẻ nút.
  const id = Number(target.closest<HTMLElement>('[data-id]')?.dataset['id']);
  const node = Number.isFinite(id) ? findLocationNode(nodes, id) : null;
  if (!node?.children?.length) {
    return null;
  }
  if (content.closest('li')?.getAttribute('aria-expanded') !== 'true') {
    content.querySelector<HTMLElement>('[data-pc-section="nodetogglebutton"]')?.click();
  }
  return node;
}

/**
 * Đóng panel đang mở bằng cú bấm vào ô (PrimeNG: bấm ô khi panel mở thì đóng). Dùng cho nút "Bỏ chọn" ở chân panel —
 * prototype đóng panel sau khi bỏ chọn, còn `cmm-treeselect` không lộ API đóng. Panel không mở thì không làm gì.
 */
export function closeLocationPanel(host: HTMLElement | null | undefined): void {
  if (document.querySelector(`.${STORAGE_LOCATION_PANEL_CLASS}`) != null) {
    host?.querySelector<HTMLElement>('.p-treeselect')?.click();
  }
}
