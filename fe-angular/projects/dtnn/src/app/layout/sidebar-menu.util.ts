import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';
import { processMenuRoute } from '@core/services/process-menu.service';
import type { SidebarMenuNode } from '@core/services/sidebar-menu.service';
import { QUALITY_REPORT_CUSTOM_ROUTES } from '../features/report-config/quality-report/rice-receipt/constants/rice-receipt.const';

/** Icon mặc định của mục cấp 1 khi `MENU_ITEM.ICON` không phải PrimeIcons (`pi pi-…`). */
const defaultImg = (code: string): MenuItemPanel['img'] => ({
  src: '/icons/menu/ic_menu_qldd.svg',
  alt: `ic_menu_${code}`,
  width: 20,
  height: 20,
});

/**
 * Cây `GET /menu-item/sidebar` → mục `cdtnn-shell-sidebar`. Hàm thuần, không sửa đầu vào.
 *
 * - Mục cấp 1 mang `level: 1` + icon. `ICON` dạng `pi pi-…` thì dùng thẳng, còn lại (trống, `fa-…` của seed
 *   29/09) dùng ảnh mặc định.
 * - Nhóm cấp 1 chỉ 1 lá con ⇒ mục đơn mang TÊN NHÓM, mở thẳng màn của lá ("Quản lý nhập hàng" = Nhập hàng).
 * - Nhóm cấp 1 không còn con hiện được (và không có `ROUTE`) ⇒ bỏ, không vẽ nhóm rỗng.
 */
export function toSidebarItems(nodes: SidebarMenuNode[]): MenuItemPanel[] {
  return nodes.map(toRootItem).filter((item): item is MenuItemPanel => item !== null);
}

function toRootItem(node: SidebarMenuNode): MenuItemPanel | null {
  const decor: Partial<MenuItemPanel> = node.icon?.startsWith('pi ')
    ? { level: 1, icon: node.icon }
    : { level: 1, img: defaultImg(node.code) };
  const children = node.children ?? [];
  if (!children.length) {
    return node.route ? { id: node.code, label: node.label, routerLink: node.route, ...decor } : null;
  }
  const onlyLeaf = singleLeafChild(node);
  if (onlyLeaf) {
    return { id: node.code, label: node.label, routerLink: leafRoute(onlyLeaf), ...decor };
  }
  return { id: node.code, label: node.label, arrow: true, items: children.map(toChildItem), ...decor };
}

function toChildItem(node: SidebarMenuNode): MenuItemPanel {
  if (node.children?.length || node.type === 'REPORT_GROUP') {
    return { id: node.code, label: node.label, arrow: true, items: (node.children ?? []).map(toChildItem) };
  }
  return { id: node.code, label: node.label, routerLink: leafRoute(node) };
}

/**
 * Lá báo cáo: màn riêng nếu có (vd Báo cáo chất lượng), không thì màn Xem/Xuất dùng chung. Lá `MENU_ITEM`
 * theo `ROUTE`; trống ⇒ `/document-dynamic/menu/{MENU_CODE}` (BE chặn lá có quy trình trỏ sang mã khác).
 */
function leafRoute(node: SidebarMenuNode): string {
  if (node.type === 'REPORT') {
    return QUALITY_REPORT_CUSTOM_ROUTES[node.code] ?? `/report/viewer/${node.code}`;
  }
  return node.route || processMenuRoute(node.code);
}

/**
 * Nhóm chỉ có ĐÚNG 1 mục con và mục đó là lá ⇒ trả lá ấy; không thì `null`. Quản trị thêm mục con thứ 2
 * trong DB là nhóm tự bung được lại như cũ.
 */
export function singleLeafChild<T extends { children?: T[] | null }>(node: T): T | null {
  const children = node.children ?? [];
  if (children.length !== 1) {
    return null;
  }
  const only = children[0];
  return only.children?.length ? null : only;
}
