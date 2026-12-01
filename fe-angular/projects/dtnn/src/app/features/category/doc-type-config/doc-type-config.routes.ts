import { Routes } from '@angular/router';
import { DocTypeService } from '../doc-type/services/doc-type.service';
import { DocTypeStore } from '../doc-type/store/doc-type.store';
import { DocTypeConfigFacade } from './doc-type-config.facade';

/**
 * Route riêng của màn "Hệ thống → Danh mục chứng từ" (bản đầy đủ 9 tab). Dùng lại
 * `DocTypeService`/`DocTypeStore` của `doc-type` gốc (cùng backend, cùng state phân trang) —
 * chỉ khác facade + popup cấu hình.
 */
export const DOC_TYPE_CONFIG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/doc-type-config-list/doc-type-config-list.component').then((m) => m.DocTypeConfigListComponent),
    providers: [DocTypeStore, DocTypeConfigFacade, DocTypeService],
  },
];
