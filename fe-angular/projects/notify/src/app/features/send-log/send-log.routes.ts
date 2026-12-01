import type { Routes } from '@angular/router';
import { SendLogService } from './services/send-log.service';
import { SendLogFacade } from './send-log.facade';
import { SendLogStore } from './store/send-log.store';

export const SEND_LOG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/send-log-list/send-log-list.component').then((m) => m.SendLogListComponent),
    // Provide ở ROUTE (Rule §3, §5): state huỷ khi rời màn, không dính sang lần vào sau.
    //
    // KHÔNG khai route con `/:id` — chi tiết mở DIALOG. Backend cũng không có endpoint chi tiết
    // cho log gửi: `POST /notify-send-log/search` đã trả đủ mọi field.
    providers: [SendLogStore, SendLogFacade, SendLogService],
  },
];
