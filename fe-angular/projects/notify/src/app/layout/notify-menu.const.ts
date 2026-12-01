import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';

/**
 * Menu của app NOTIFY — chỉ những màn app này thực sự có route.
 *
 * Thêm màn mới thì thêm ở đây + `app.routes.ts` của project này — 2 chỗ, đều do mình sở hữu.
 *
 * ⚠️ Là HÀM chứ không phải `const`, vì `MenuPanelUtil` **sửa thẳng** vào các object item
 * (`active`, `choosed`). Export một mảng cấp module thì trạng thái highlight dính lại trên
 * singleton đó, còn sống qua cả lần huỷ/dựng lại layout.
 *
 * `level: 1` chỉ đặt cho nhóm gốc: `MenuPanelUtil` dùng nó để chặn nhóm gốc thành "active".
 *
 * Cây này chỉ SÂU 2 CẤP (nhóm > màn) nên `NotifyLayoutComponent.syncActiveFromUrl` không phải làm
 * gì đặc biệt — nhưng nó vẫn duyệt đệ quy, thêm cấp 3 sau này không phải sửa layout.
 */
export function createNotifyMenu(): MenuItemPanel[] {
  return [
    {
      label: 'Thông báo',
      img: { src: '/icons/menu/ic_menu_qldd.svg', alt: 'ic_menu_thong_bao', width: 20, height: 20 },
      arrow: true,
      level: 1,
      items: [
        {
          // Template email / SMS / notify web / notify mobile theo đơn vị và phân hệ.
          label: 'Cấu hình template',
          routerLink: '/template',
        },
        {
          // Khai bao app/web nhan thong bao: kenh, dia chi goc, phan he phuc vu, khoa Firebase.
          label: 'Ứng dụng nhận thông báo',
          routerLink: '/client-app',
        },
        {
          // Tra cuu lich su gui: gui cho ai, kenh nao, thanh cong hay khong va VI SAO khong.
          label: 'Log gửi thông báo',
          routerLink: '/send-log',
        },
      ],
    },
  ];
}
