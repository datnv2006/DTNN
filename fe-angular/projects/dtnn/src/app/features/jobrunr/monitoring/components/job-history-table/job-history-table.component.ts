import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TooltipModule } from 'primeng/tooltip';
import type { IActive } from '../../dto/monitoring.dto';
import { MonitoringFacade } from '../../monitoring.facade';
import { JOB_HISTORY_LIST_COLUMNS } from './job-history-table.const';

@Component({
  selector: 'cdtnn-job-history-table',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TranslatePipe,
    TooltipModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    RowActionsComponent,
    StatusBadgeDirective,
  ],
  templateUrl: './job-history-table.component.html',
  styleUrl: './job-history-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JobHistoryTableComponent implements OnInit {
  readonly facade = inject(MonitoringFacade);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly translate = inject(TranslateService);

  @ViewChild('idColTemplate', { static: true }) idColTemplate!: TemplateRef<unknown>;
  @ViewChild('jobNameColTemplate', { static: true }) jobNameColTemplate!: TemplateRef<unknown>;
  @ViewChild('createdAtColTemplate', { static: true }) createdAtColTemplate!: TemplateRef<unknown>;
  @ViewChild('scheduledTimeColTemplate', { static: true }) scheduledTimeColTemplate!: TemplateRef<unknown>;
  @ViewChild('stateColTemplate', { static: true }) stateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly searchKeyword = signal<string>('');
  readonly pageSizeOptions = [
    { value: 10, label: '10' },
    { value: 20, label: '20' },
    { value: 50, label: '50' },
  ];
  /** Ẩn/hiện cột do nút chọn cột của cdtnn-table lo (bật mặc định trong core). */
  readonly columnDefinitions = signal<ColumnDefinition[][]>([]);

  readonly tableProps = computed(() => ({
    isShowOrder: true,
    // Truyền KHOÁ — tiêu đề cột STT được core dịch bằng pipe (đổi ngôn ngữ/F5 vẫn đúng).
    colOrderName: 'monitoring.history.column.stt',
    // Sắp xếp bằng tiêu đề cột của core; lazy => bảng không tự sắp, facade sắp (xem handleTableSort).
    isSortColumn: true,
    lazy: true,
    scrollable: true,
    loading: this.facade.loadingHistory(),
    paginator: false,
    rowHover: true,
    isClickRecord: true,
    rowHighlightCondition: (rowData: unknown) =>
      !!(rowData as IActive)?.id && (rowData as IActive).id === this.facade.selectedJobDetail()?.id,
    rowHighlightStyle: {
      'background-color': 'var(--p-primary-50, #fef2f2)',
    },
    emptyMessage: this.translate.instant('monitoring.state.empty'),
  }));

  ngOnInit(): void {
    this.columnDefinitions.set(
      JOB_HISTORY_LIST_COLUMNS({
        idTemplate: this.idColTemplate,
        jobNameTemplate: this.jobNameColTemplate,
        createdAtTemplate: this.createdAtColTemplate,
        scheduledTimeTemplate: this.scheduledTimeColTemplate,
        stateTemplate: this.stateColTemplate,
        actionTemplate: this.actionColTemplate,
      }),
    );
  }

  handleSearchInput(val: string): void {
    this.searchKeyword.set(val);
    this.facade.setKeyword(val);
  }

  /** Sự kiện sắp xếp của `cdtnn-table` (order 1 = tăng, -1 = giảm) → facade sắp theo giá trị suy riêng. */
  handleTableSort(event: { field?: string; order?: number }): void {
    this.facade.applyTableSort(event.field, event.order);
  }

  handleRowClick(record: unknown): void {
    if (record) {
      this.facade.selectJob(record as IActive);
    }
  }

  canDeleteJob(job?: IActive): boolean {
    if (!job) {
      return false;
    }
    const state = job.state || '';
    // BR-MON-07: được xóa job chờ/lên lịch/xong/lỗi; không xóa PROCESSING (đang chạy) và DELETED (đã xóa).
    return (
      state === 'SCHEDULED' ||
      state === 'RECURRING' ||
      state === 'ENQUEUED' ||
      state === 'SUCCEEDED' ||
      state === 'FAILED'
    );
  }

  handleDeleteJob(job: IActive): void {
    const jobId = job?.id;
    if (!jobId) {
      return;
    }

    this.feedback.confirm({
      titleKey: 'monitoring.message.deleteJobTitle',
      descriptionKey: 'monitoring.message.deleteJobConfirmMsg',
      btnConfirmLabel: 'common.delete',
      btnCancelLabel: 'common.cancel',
      onConfirm: () => {
        this.facade.deleteJob(jobId);
      },
    });
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    // Paginator đếm trang từ 1, facade/backend đếm từ 0; đổi số bản ghi/trang thì quay về trang đầu.
    const pageSizeChanged = event.recordPerPage !== this.facade.pageSize();
    const targetPage = pageSizeChanged ? 0 : Math.max(0, event.currentPage - 1);
    this.facade.setPage(targetPage, event.recordPerPage);
  }

  getBadgeStatus(state?: string): StatusType {
    switch (state) {
      case 'SUCCEEDED':
        return 'active';
      case 'FAILED':
        return 'danger';
      case 'PROCESSING':
      case 'ENQUEUED':
      case 'SCHEDULED':
      case 'RECURRING':
        return 'blue';
      default:
        return 'disabled';
    }
  }

  getStateLabel(state?: string): string {
    if (!state) {
      return this.translate.instant('monitoring.stage.UNKNOWN');
    }
    const key = `monitoring.stage.${state}`;
    const translated = this.translate.instant(key);
    return translated !== key ? translated : state;
  }
}
