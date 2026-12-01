import { Routes } from '@angular/router';

export const DOCUMENT_DYNAMIC_ROUTES: Routes = [
  {
    path: '',
    redirectTo: 'export',
    pathMatch: 'full',
  },
  // Lá menu động (MENU_ITEM) — chiều nhập/xuất suy từ MODULE_CODE của mục, không nằm trên URL.
  // 3 route phải đứng TRƯỚC `:direction/...`, không thì `menu/NHAP_HANG_QT` bị hiểu là direction=menu, id=NHAP_HANG_QT.
  // Bấm menu ⇒ DANH SÁCH; Lập mới / Xem / Sửa ⇒ màn form, mang `?goods=&method=` để giữ lựa chọn.
  {
    path: 'menu/:menuCode',
    loadComponent: () => import('./pages/document-list/document-list.component').then((m) => m.DocumentListComponent),
  },
  {
    path: 'menu/:menuCode/create',
    loadComponent: () =>
      import('./pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
        (m) => m.DynamicDocumentWorkspaceComponent,
      ),
  },
  {
    path: 'menu/:menuCode/:id',
    loadComponent: () =>
      import('./pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
        (m) => m.DynamicDocumentWorkspaceComponent,
      ),
  },
  {
    path: ':direction/create',
    loadComponent: () =>
      import('./pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
        (m) => m.DynamicDocumentWorkspaceComponent,
      ),
  },
  {
    path: ':direction/:id',
    loadComponent: () =>
      import('./pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
        (m) => m.DynamicDocumentWorkspaceComponent,
      ),
  },
  {
    path: ':direction',
    pathMatch: 'full',
    loadComponent: () => import('./pages/document-list/document-list.component').then((m) => m.DocumentListComponent),
  },
];
