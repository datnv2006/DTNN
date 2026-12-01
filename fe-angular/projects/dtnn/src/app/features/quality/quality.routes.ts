import type { Routes } from '@angular/router';
import { QualityCriteriaFacade } from './criteria/quality-criteria.facade';
import { QualityCriteriaService } from './criteria/services/quality-criteria.service';
import { QualityCriteriaStore } from './criteria/store/quality-criteria.store';
import { DocRegisterFacade } from './doc-register/doc-register.facade';
import { DocRegisterStore } from './doc-register/store/doc-register.store';
import { MaintenanceFacade } from './maintenance/maintenance.facade';
import { MaintenanceService } from './maintenance/services/maintenance.service';
import { MaintenanceStore } from './maintenance/store/maintenance.store';
import { PreservationBookFacade } from './preservation-book/preservation-book.facade';
import { PreservationBookService } from './preservation-book/services/preservation-book.service';
import { PreservationBookStore } from './preservation-book/store/preservation-book.store';
import { QualityOptionService } from './shared/services/quality-option.service';

/**
 * Route của phân hệ **Quản lý chất lượng hàng** — 8 màn, khớp với mục menu khai ở
 * `layout/dtnn-menu.const.ts`. Hai màn chứng từ ("Quy trình kiểm tra kho", "Kiểm tra chất lượng")
 * dùng chung `QualityDocTabsComponent`: tab biên bản đọc từ AP_DOMAIN, form đi máy chứng từ động.
 *
 * Store/Facade/Service của MỖI màn khai trong `providers` của chính route đó nên chỉ sống khi màn
 * đang mở: rời màn là Angular hủy, không giữ state cũ và không rò bộ nhớ. `QualityOptionService`
 * lặp lại ở nhiều route là CỐ Ý — mỗi màn có cache danh mục riêng, không dùng chung instance.
 *
 * Hai mục đầu dùng CHUNG `CriteriaListComponent`, tách nhau bằng `data.warehouseScope`: cùng bảng
 * `QUALITY_CRITERIA_SET`, chỉ khác `criteriaGroup` và vài ô form.
 */
export const QUALITY_ROUTES: Routes = [
  {
    path: 'chi-tieu-chat-luong',
    loadComponent: () =>
      import('./criteria/pages/criteria-list/criteria-list.component').then((m) => m.CriteriaListComponent),
    data: { warehouseScope: false },
    providers: [QualityCriteriaService, QualityCriteriaStore, QualityCriteriaFacade, QualityOptionService],
  },
  {
    path: 'chi-tieu-kho',
    loadComponent: () =>
      import('./criteria/pages/criteria-list/criteria-list.component').then((m) => m.CriteriaListComponent),
    data: { warehouseScope: true },
    providers: [QualityCriteriaService, QualityCriteriaStore, QualityCriteriaFacade, QualityOptionService],
  },
  {
    path: 'quy-trinh-kiem-tra-kho',
    children: [
      {
        path: '',
        loadComponent: () =>
          import('./doc-tabs/pages/quality-doc-tabs/quality-doc-tabs.component').then((m) => m.QualityDocTabsComponent),
        data: { screen: 'KHO' },
      },
      {
        path: 'create',
        loadComponent: () =>
          import('@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
            (m) => m.DynamicDocumentWorkspaceComponent,
          ),
        data: { hideTree: true },
      },
      {
        path: ':id',
        loadComponent: () =>
          import('@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
            (m) => m.DynamicDocumentWorkspaceComponent,
          ),
        data: { hideTree: true },
      },
    ],
  },
  {
    path: 'kiem-tra-chat-luong',
    children: [
      {
        path: '',
        loadComponent: () =>
          import('./doc-tabs/pages/quality-doc-tabs/quality-doc-tabs.component').then((m) => m.QualityDocTabsComponent),
        data: { screen: 'KTCL' },
      },
      {
        path: 'create',
        loadComponent: () =>
          import('@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
            (m) => m.DynamicDocumentWorkspaceComponent,
          ),
        data: { hideTree: true },
      },
      {
        path: ':id',
        loadComponent: () =>
          import('@features/document-dynamic/pages/dynamic-document-workspace/dynamic-document-workspace.component').then(
            (m) => m.DynamicDocumentWorkspaceComponent,
          ),
        data: { hideTree: true },
      },
    ],
  },
  {
    path: 'so-theo-doi-bao-quan',
    loadComponent: () =>
      import('./preservation-book/pages/preservation-book-list/preservation-book-list.component').then(
        (m) => m.PreservationBookListComponent,
      ),
    providers: [PreservationBookService, PreservationBookStore, PreservationBookFacade, QualityOptionService],
  },
  {
    path: 'bao-hanh-bao-duong',
    loadComponent: () =>
      import('./maintenance/pages/maintenance-list/maintenance-list.component').then(
        (m) => m.MaintenanceListComponent,
      ),
    providers: [MaintenanceService, MaintenanceStore, MaintenanceFacade, QualityOptionService],
  },
  {
    // Giữ nguyên đường dẫn `tra-cuu-chung-tu` (menu "Quản lý chứng thư" trỏ vào đây); màn mới thay màn Tra cứu chứng
    // từ cũ. `DocRegisterService` là `providedIn: 'root'` nên không khai ở đây — popup mở qua DialogService chỉ thấy
    // injector gốc.
    path: 'tra-cuu-chung-tu',
    loadComponent: () =>
      import('./doc-register/pages/doc-register-list/doc-register-list.component').then(
        (m) => m.DocRegisterListComponent,
      ),
    providers: [DocRegisterStore, DocRegisterFacade],
  },
  {
    path: '',
    redirectTo: 'chi-tieu-chat-luong',
    pathMatch: 'full',
  },
];
