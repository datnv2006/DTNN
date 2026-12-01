import type { SidebarMenuNode } from '@core/services/sidebar-menu.service';
import { singleLeafChild, toSidebarItems } from './sidebar-menu.util';

const menu = (code: string, route: string | null, children: SidebarMenuNode[] = [], icon?: string): SidebarMenuNode => ({
  type: 'MENU',
  code,
  label: `Nhãn ${code}`,
  route,
  icon,
  children,
});

describe('sidebar-menu.util', () => {
  describe('toSidebarItems', () => {
    it('mục gốc có ROUTE, không con ⇒ mục đơn; ICON pi dùng thẳng', () => {
      const [home] = toSidebarItems([menu('VIEC_CUA_TOI', '/', [], 'pi pi-briefcase')]);

      expect(home.routerLink).toBe('/');
      expect(home.icon).toBe('pi pi-briefcase');
      expect(home.img).toBeUndefined();
      expect(home['level']).toBe(1);
    });

    it('nhóm gốc 1 lá ⇒ mục đơn mang tên nhóm, mở màn của lá; ICON không phải pi ⇒ ảnh mặc định', () => {
      const [nhap] = toSidebarItems([
        menu('NHAP_HANG', null, [menu('NHAP_HANG_QT', '/document-dynamic/menu/NHAP_HANG_QT')], 'fa-truck-loading'),
      ]);

      expect(nhap.label).toBe('Nhãn NHAP_HANG');
      expect(nhap.routerLink).toBe('/document-dynamic/menu/NHAP_HANG_QT');
      expect(nhap.items).toBeUndefined();
      expect(nhap.icon).toBeUndefined();
      expect(nhap.img?.alt).toBe('ic_menu_NHAP_HANG');
    });

    it('nhóm gốc rỗng (không con, không ROUTE) ⇒ bỏ', () => {
      expect(toSidebarItems([menu('RONG', null)])).toEqual([]);
    });

    it('báo cáo: nhóm thành nhóm bung được, lá trỏ /report/viewer/{mã} hoặc màn riêng', () => {
      const [baoCao] = toSidebarItems([
        menu('BAO_CAO', null, [
          menu('BC_XEM_XUAT', '/report/viewer'),
          {
            type: 'REPORT_GROUP',
            code: 'NHOM_CL',
            label: 'Chất lượng',
            children: [
              { type: 'REPORT', code: 'BC_1', label: 'BC 1' },
              { type: 'REPORT', code: 'CLGNK', label: 'BC CL nhập' },
            ],
          },
        ]),
      ]);

      const nhom = baoCao.items?.[1];
      expect(nhom?.items?.map((i) => i.routerLink)).toEqual(['/report/viewer/BC_1', '/report/quality/rice-receipt']);
    });

    it('lá MENU không ROUTE ⇒ /document-dynamic/menu/{mã}; nhóm con nhiều cấp giữ nguyên', () => {
      const [ht] = toSidebarItems([
        menu('HE_THONG', null, [
          menu('HT_QL_PHAN_QUYEN', null, [menu('HT_PQ_QUY_TAC', '/permission-config/rule')]),
          menu('LA_KHONG_ROUTE', null),
        ]),
      ]);

      expect(ht.items?.[0].items?.[0].routerLink).toBe('/permission-config/rule');
      expect(ht.items?.[1].routerLink).toBe('/document-dynamic/menu/LA_KHONG_ROUTE');
    });
  });

  describe('singleLeafChild', () => {
    it('≥2 con, 1 con là nhóm, hoặc rỗng ⇒ null', () => {
      expect(singleLeafChild(menu('G', null, [menu('A', '/a'), menu('B', '/b')]))).toBeNull();
      expect(singleLeafChild(menu('G', null, [menu('SUB', null, [menu('A', '/a')])]))).toBeNull();
      expect(singleLeafChild(menu('G', null))).toBeNull();
    });
  });
});
