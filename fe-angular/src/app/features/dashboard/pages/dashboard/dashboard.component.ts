import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MainLayoutComponent } from '../../../../layout/main-layout/main-layout.component';
import { CdtnnMetricCardComponent } from '@cdtnn-core/ui';

@Component({
  selector: 'cdtnn-dashboard',
  imports: [MainLayoutComponent, CdtnnMetricCardComponent],
  templateUrl: './dashboard.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  standalone: true,
})
export class DashboardComponent {}
