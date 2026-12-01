import { Routes } from '@angular/router';
import { ProcessListFacade } from './process-list.facade';
import { ProcessListStore } from './store/process-list.store';
import { ProcessListService } from './services/process-list.service';

export const PROCESS_LIST_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/process-page/process-page.component').then((m) => m.ProcessPageComponent),
    // Provider ở cấp route: danh sách và designer dùng CÙNG một facade/store, nên state phân trang
    // + dòng đang chọn còn nguyên khi bấm Quay lại từ designer.
    providers: [ProcessListStore, ProcessListFacade, ProcessListService],
  },
];
