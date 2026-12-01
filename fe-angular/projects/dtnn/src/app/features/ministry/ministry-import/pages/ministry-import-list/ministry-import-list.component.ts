import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MinistryListComponent } from '../../../shared/components/ministry-list/ministry-list.component';
import { MinistryImportFacade } from '../../ministry-import.facade';

/** Màn Nhập hàng từ các Bộ/Ngành — giao diện và luồng dùng chung ở `cdtnn-ministry-list`. */
@Component({
  selector: 'cdtnn-ministry-import-list',
  standalone: true,
  imports: [MinistryListComponent],
  template: '<cdtnn-ministry-list [facade]="facade" />',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryImportListComponent {
  readonly facade = inject(MinistryImportFacade);
}
