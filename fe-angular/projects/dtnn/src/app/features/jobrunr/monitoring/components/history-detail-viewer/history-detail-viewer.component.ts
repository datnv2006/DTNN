import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import type { IJobHistory, ILogLineArray } from '../../dto/monitoring.dto';
import { MonitoringFacade } from '../../monitoring.facade';

interface StageViewModel extends IJobHistory {
  stageKey: string;
  isExpanded: boolean;
  logs: ILogLineArray[];
}

@Component({
  selector: 'cdtnn-history-detail-viewer',
  standalone: true,
  imports: [CommonModule, TranslateModule, CmmButtonComponent],
  templateUrl: './history-detail-viewer.component.html',
  styleUrl: './history-detail-viewer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HistoryDetailViewerComponent {
  readonly facade = inject(MonitoringFacade);
  private readonly translate = inject(TranslateService);

  readonly expandedMap = signal<Record<string, boolean>>({});

  toggleStage(key: string): void {
    this.expandedMap.update((map) => ({
      ...map,
      [key]: map[key] === undefined ? false : !map[key],
    }));
  }

  isStageExpanded(key: string, defaultOpen: boolean): boolean {
    const val = this.expandedMap()[key];
    return val !== undefined ? val : defaultOpen;
  }

  readonly stages = computed<StageViewModel[]>(() => {
    const job = this.facade.selectedJobDetail();
    if (!job) {
      return [];
    }

    const historyData = job.jobHistory || job.jobStates || [];

    // Extract all log lines from metadata
    const allLogs: ILogLineArray[] = [];
    if (job.metadata) {
      Object.keys(job.metadata).forEach((k) => {
        if (k.startsWith('jobRunrDashboardLog-') && job.metadata?.[k]?.logLines) {
          allLogs.push(...(job.metadata[k]?.logLines || []));
        }
      });
    }

    return historyData.map((h, idx) => {
      const stageKey = `${h.state || h.name || 'STAGE'}-${idx}`;
      return {
        ...h,
        stageKey,
        isExpanded: this.isStageExpanded(stageKey, idx === historyData.length - 1),
        logs: h.state === 'PROCESSING' ? allLogs : [],
      };
    });
  });

  /**
   * Tên trợ năng của đầu giai đoạn: trạng thái, lý do, thời gian và đang mở/thu gọn. `ariaLabel` thay
   * nội dung hiển thị khi trình đọc màn hình đọc nút, nên phải gồm đủ phần chữ đang hiện; thêm trạng thái
   * mở/đóng để bù cho `aria-expanded` mà `cmm-button` chưa hỗ trợ.
   */
  getStageAriaLabel(stage: StageViewModel): string {
    const title = this.translate.instant('monitoring.stage.' + (stage.state || 'UNKNOWN'));
    const reason = stage.reason ? ` - ${stage.reason}` : '';
    const state = this.translate.instant(stage.isExpanded ? 'monitoring.detail.expanded' : 'monitoring.detail.collapsed');
    return `${title}${reason}, ${stage.createdAt || '-'}, ${state}`;
  }

  getStageIcon(state?: string): string {
    switch (state) {
      case 'SCHEDULED':
        return 'pi pi-clock';
      case 'ENQUEUED':
        return 'pi pi-hourglass';
      case 'PROCESSING':
        return 'pi pi-cog';
      case 'SUCCEEDED':
        return 'pi pi-check';
      case 'DELETED':
        return 'pi pi-trash';
      case 'FAILED':
        return 'pi pi-times';
      default:
        return 'pi pi-circle';
    }
  }

  getStageColorClass(state?: string): string {
    switch (state) {
      case 'SCHEDULED':
        return 'stage--scheduled';
      case 'ENQUEUED':
        return 'stage--enqueued';
      case 'PROCESSING':
        return 'stage--processing';
      case 'SUCCEEDED':
        return 'stage--succeeded';
      case 'DELETED':
        return 'stage--deleted';
      case 'FAILED':
        return 'stage--failed';
      default:
        return 'stage--default';
    }
  }

  getLogLevelClass(level?: string): string {
    switch (level) {
      case 'ERROR':
        return 'log-level--error';
      case 'WARN':
        return 'log-level--warn';
      case 'INFO':
        return 'log-level--info';
      default:
        return 'log-level--default';
    }
  }
}
