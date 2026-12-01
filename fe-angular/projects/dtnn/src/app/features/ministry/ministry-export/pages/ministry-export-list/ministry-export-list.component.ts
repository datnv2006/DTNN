import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MinistryListComponent } from '../../../shared/components/ministry-list/ministry-list.component';
import { MinistryExportFacade } from '../../ministry-export.facade';

/** Màn Xuất hàng từ các Bộ/Ngành — giao diện và luồng dùng chung ở `cdtnn-ministry-list`. */
@Component({
  selector: 'cdtnn-ministry-export-list',
  standalone: true,
  imports: [MinistryListComponent],
  template: '<cdtnn-ministry-list [facade]="facade" />',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryExportListComponent {
  readonly facade = inject(MinistryExportFacade);
}
