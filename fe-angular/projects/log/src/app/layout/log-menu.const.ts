import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';

/**
 * Menu của app LOG — chỉ những màn app này thực sự có route.
 *
 * Thêm màn mới thì thêm ở đây + `app.routes.ts` của project này — 2 chỗ, đều do mình sở hữu.
 *
 * ⚠️ Là HÀM chứ không phải `const`, vì `MenuPanelUtil` **sửa thẳng** vào các object item
 * (`active`, `choosed`). Export một mảng cấp module thì trạng thái highlight dính lại trên
 * singleton đó, còn sống qua cả lần huỷ/dựng lại layout.
 *
 * `level: 1` chỉ đặt cho nhóm gốc: `MenuPanelUtil` dùng nó để chặn nhóm gốc thành "active".
 *
 * Cây này chỉ SÂU 2 CẤP (nhóm > màn) nên `LogLayoutComponent.syncActiveFromUrl` không phải làm
 * gì đặc biệt — nhưng nó vẫn duyệt đệ quy, thêm cấp 3 sau này không phải sửa layout.
 */
export function createLogMenu(): MenuItemPanel[] {
  return [
    {
      label: 'Tra cứu log',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_tra_cuu_log', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          // Lịch sử thay đổi dữ liệu — audit_log/table_log/column_log trên MongoDB.
          label: 'Lịch sử thay đổi dữ liệu',
          routerLink: '/audit-log',
        },
        {
          // Log lượt gọi HTTP 2 chiều — http_exchange_log trên MongoDB.
          label: 'Log lượt gọi HTTP',
          routerLink: '/http-log',
        },
      ],
    },
    {
      label: 'Cấu hình',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_cau_hinh', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          // Danh mục app ghi vết — AUDIT_CLIENT_APP của log-service.
          label: 'Ứng dụng ghi log',
          routerLink: '/audit-client-app',
        },
      ],
    },
  ];
}
