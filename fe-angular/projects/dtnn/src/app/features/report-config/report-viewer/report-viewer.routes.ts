import { Routes } from '@angular/router';
import { ReportInstanceActionsFacade } from './report-instance-actions.facade';
import { ReportViewerFacade } from './report-viewer.facade';
import { ReportViewerService } from './services/report-viewer.service';
import { ReportViewerStore } from './store/report-viewer.store';

/**
 * `''` = màn catalog (chưa chọn báo cáo), giữ cho bookmark cũ `/report/viewer` còn dùng được.
 * `':code'` = mở thẳng một báo cáo, đây là đích của các lá menu động (xem `dtnn-layout.component.ts`).
 *
 * 2 route DÙNG CHUNG một component: Angular KHÔNG dựng lại component khi chỉ đổi param, nên
 * `ReportViewerComponent` phải theo dõi `paramMap` chứ không đọc `snapshot` một lần.
 */
export const REPORT_VIEWER_ROUTES: Routes = [
  {
    path: '',
    // `pathMatch: 'full'` là CỐ Ý. Mặc định của path rỗng là `'prefix'` — vẫn ra đúng kết quả nhờ
    // Angular quay lui sang `':code'`, nhưng đúng kiểu ăn may. Khai rõ thì không phải đoán.
    pathMatch: 'full',
    loadComponent: () =>
      import('./pages/report-viewer/report-viewer.component').then((m) => m.ReportViewerComponent),
    providers: [ReportViewerStore, ReportViewerFacade, ReportViewerService, ReportInstanceActionsFacade],
  },
  {
    path: ':code',
    loadComponent: () =>
      import('./pages/report-viewer/report-viewer.component').then((m) => m.ReportViewerComponent),
    providers: [ReportViewerStore, ReportViewerFacade, ReportViewerService, ReportInstanceActionsFacade],
  },
];
