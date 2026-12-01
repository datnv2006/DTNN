import type { Routes } from '@angular/router';
import { DocumentManagementFacade } from './document-management.facade';
import { DocumentManagementService } from './services/document-management.service';
import { DocumentManagementStore } from './store/document-management.store';

/**
 * Route `/document-management` — Quản lý văn bản.
 *
 * Provide ở route CHA để danh sách + trang Thêm mới / Sửa / Xem dùng chung một facade (danh mục Loại hàng, Hình thức) trong
 * phiên. `new` phải đứng TRƯỚC `:id`, nếu không "new" bị đọc là id. `:id` là `DOC_HEADER_ID` của chứng từ động.
 */
export const DOCUMENT_MANAGEMENT_ROUTES: Routes = [
  {
    path: '',
    providers: [DocumentManagementStore, DocumentManagementFacade, DocumentManagementService],
    children: [
      {
        path: '',
        loadComponent: () =>
          import('./pages/document-management-list/document-management-list.component').then(
            (c) => c.DocumentManagementListComponent,
          ),
      },
      {
        path: 'new',
        data: { mode: 'add' },
        loadComponent: () =>
          import('./pages/document-management-detail/document-management-detail.component').then(
            (c) => c.DocumentManagementDetailComponent,
          ),
      },
      {
        path: ':id/edit',
        data: { mode: 'edit' },
        loadComponent: () =>
          import('./pages/document-management-detail/document-management-detail.component').then(
            (c) => c.DocumentManagementDetailComponent,
          ),
      },
      {
        path: ':id',
        data: { mode: 'view' },
        loadComponent: () =>
          import('./pages/document-management-detail/document-management-detail.component').then(
            (c) => c.DocumentManagementDetailComponent,
          ),
      },
    ],
  },
];
