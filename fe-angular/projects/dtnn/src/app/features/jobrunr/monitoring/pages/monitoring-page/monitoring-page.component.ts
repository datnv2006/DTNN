import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslateModule } from '@ngx-translate/core';
import { MonitoringService } from '../../services/monitoring.service';
import { MonitoringFacade } from '../../monitoring.facade';
import { ThreadTreePanelComponent } from '../../components/thread-tree-panel/thread-tree-panel.component';
import { DashboardStatsComponent } from '../../components/dashboard-stats/dashboard-stats.component';
import { JobHistoryTableComponent } from '../../components/job-history-table/job-history-table.component';
import { HistoryDetailViewerComponent } from '../../components/history-detail-viewer/history-detail-viewer.component';

@Component({
  selector: 'cdtnn-monitoring-page',
  standalone: true,
  imports: [
    CommonModule,
    TranslateModule,
    ThreadTreePanelComponent,
    DashboardStatsComponent,
    JobHistoryTableComponent,
    HistoryDetailViewerComponent,
  ],
  providers: [MonitoringService, MonitoringFacade],
  templateUrl: './monitoring-page.component.html',
  styleUrl: './monitoring-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MonitoringPageComponent implements OnInit, OnDestroy {
  readonly facade = inject(MonitoringFacade);

  ngOnInit(): void {
    this.facade.init();
  }

  ngOnDestroy(): void {
    this.facade.destroy();
  }
}
