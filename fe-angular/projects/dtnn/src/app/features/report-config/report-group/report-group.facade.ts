import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReportDialogMode } from '../shared/dto/report-shared.dto';
import { ReportGroupFormDialogComponent } from './components/report-group-form-dialog/report-group-form-dialog.component';
import { REPORT_GROUP_DEFAULT_SORT } from './constants/report-group.const';
import { ReportGroup, ReportGroupSearchCriteria } from './dto/report-group.dto';
import { ReportGroupService } from './services/report-group.service';
import { ReportGroupStore } from './store/report-group.store';
import { REPORT_STATUS } from '../shared/constants/report-shared.const';

@Injectable()
export class ReportGroupFacade extends FacadeRegistry {
  private readonly service = inject(ReportGroupService);
  private readonly store = inject(ReportGroupStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ReportGroupSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  init(): void {
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: ReportGroupSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(REPORT_GROUP_DEFAULT_SORT.sortField, REPORT_GROUP_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: ReportDialogMode, editData?: ReportGroup): void {
    this.dialogService
      .openDialog(ReportGroupFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey =
          mode === 'edit' ? 'reportGroup.message.updateSuccess' : 'reportGroup.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        if (mode !== 'edit') {
          this.store.setCurrentPage(0);
        }
        this.fetchList();
      });
  }

  /**
   * Xoá **mềm** (Rule §11.13) — câu chữ hộp xác nhận lấy từ `CrudFeedbackService` theo
   * component doc §confirmmodal, không tự chế riêng cho màn này (§11.7).
   */
  confirmDelete(row: ReportGroup): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.reportGroupId),
      successKey: 'common.recordInactive',
      onDone: () => this.fetchList(),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
