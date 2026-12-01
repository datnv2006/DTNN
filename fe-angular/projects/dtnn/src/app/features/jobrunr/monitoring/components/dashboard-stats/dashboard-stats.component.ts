import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { CdtnnStatTileComponent, CmmToggleswitchComponent } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { MonitoringFacade } from '../../monitoring.facade';

@Component({
  selector: 'cdtnn-dashboard-stats',
  standalone: true,
  imports: [CommonModule, TranslateModule, CmmToggleswitchComponent, CdtnnStatTileComponent],
  templateUrl: './dashboard-stats.component.html',
  styleUrl: './dashboard-stats.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardStatsComponent {
  readonly facade = inject(MonitoringFacade);

  handleStateClick(state: string): void {
    this.facade.setFilterState(this.facade.filterState() === state ? null : state);
  }

  handleRecurringClick(): void {
    this.facade.toggleRecurringView();
  }

  handleProcessStatusClick(status: 'ACTIVE' | 'INACTIVE' | null): void {
    this.facade.setProcessStatusFilter(status);
  }

  metric(value?: number): number | string {
    return this.facade.dashboardLoadError() ? '—' : (value ?? 0);
  }
}
