import type { Routes } from '@angular/router';
import { TemplateService } from './services/template.service';
import { TemplateStore } from './store/template.store';
import { TemplateFacade } from './template.facade';

export const TEMPLATE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/template-list/template-list.component').then((m) => m.TemplateListComponent),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn, không dính sang lần vào sau.
    //
    // KHÔNG khai route con `/:id` — hanx chốt 2026-09-08: thêm/sửa/copy mở DIALOG, đi theo
    // khuôn màn danh mục (`ap-domain` của dtnn), không phải trang riêng.
    providers: [TemplateStore, TemplateFacade, TemplateService],
  },
];
