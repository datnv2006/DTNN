import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReportDialogMode } from '../shared/dto/report-shared.dto';
import { ApiConfigFormDialogComponent } from './components/api-config-form-dialog/api-config-form-dialog.component';
import { API_CONFIG_DEFAULT_SORT } from './constants/api-config.const';
import { ReportApi, ApiConfigSearchCriteria } from './dto/api-config.dto';
import { ApiConfigService } from './services/api-config.service';
import { ApiConfigStore } from './store/api-config.store';
import { REPORT_STATUS } from '../shared/constants/report-shared.const';

@Injectable()
export class ApiConfigFacade extends FacadeRegistry {
  private readonly service = inject(ApiConfigService);
  private readonly store = inject(ApiConfigStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ApiConfigSearchCriteria = {};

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

  search(criteria: ApiConfigSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(API_CONFIG_DEFAULT_SORT.sortField, API_CONFIG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: ReportDialogMode, editData?: ReportApi): void {
    this.dialogService
      .openDialog(ApiConfigFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey =
          mode === 'edit' ? 'reportApi.message.updateSuccess' : 'reportApi.message.createSuccess';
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
  confirmDelete(row: ReportApi): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.reportApiId),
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
