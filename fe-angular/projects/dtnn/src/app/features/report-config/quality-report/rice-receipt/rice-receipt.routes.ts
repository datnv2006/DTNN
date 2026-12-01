import { Routes } from '@angular/router';
import { ReportDomainOptionService } from '../../shared/services/report-domain-option.service';
import { RiceReceiptService } from './services/rice-receipt.service';
import { RiceReceiptFacade } from './rice-receipt.facade';
import { RiceReceiptStore } from './store/rice-receipt.store';

/** Màn Báo cáo chất lượng gạo nhập kho; Store / Facade / Service khai ở route để mỗi lần vào là state sạch. */
export const RICE_RECEIPT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/rice-receipt-list/rice-receipt-list.component').then((m) => m.RiceReceiptListComponent),
    // ReportDomainOptionService: đọc Danh mục dùng chung (AP_DOMAIN) cho màn báo cáo, cache trong một lần vào màn.
    providers: [RiceReceiptStore, RiceReceiptFacade, RiceReceiptService, ReportDomainOptionService],
  },
];
