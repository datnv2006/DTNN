import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReportDialogMode } from '../shared/dto/report-shared.dto';
import { REPORT_STATUS } from '../shared/constants/report-shared.const';
import { ConnectionFormDialogComponent } from './components/connection-form-dialog/connection-form-dialog.component';
import { ConnectionSearchCriteria, ReportConnection } from './dto/connection.dto';
import { ConnectionService } from './services/connection.service';
import { ConnectionStore } from './store/connection.store';
import { CONNECTION_DEFAULT_SORT } from './constants/connection.const';

/** Điều phối service ↔ store, mở dialog, toast, confirm. Không gọi `HttpClient` trực tiếp. */
@Injectable()
export class ConnectionFacade extends FacadeRegistry {
  private readonly service = inject(ConnectionService);
  private readonly store = inject(ConnectionStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ConnectionSearchCriteria = {};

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

  search(criteria: ConnectionSearchCriteria): void {
    this.currentCriteria = criteria;
    // Đổi điều kiện lọc -> về trang 1 (Rule §11.6).
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(CONNECTION_DEFAULT_SORT.sortField, CONNECTION_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /** Sắp xếp do SERVER làm — chỉ ghi lại tiêu chí rồi gọi lại API (Rule §11.6). */
  changeSort(field: string, direction: string): void {
    this.store.setSort(field, direction);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  openFormDialog(mode: ReportDialogMode, editData?: ReportConnection): void {
    this.dialogService
      .openDialog(ConnectionFormDialogComponent, { mode, editData }, { width: '840px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey =
          mode === 'edit' ? 'reportConnection.message.updateSuccess' : 'reportConnection.message.createSuccess';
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
  confirmDelete(row: ReportConnection): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.reportConnectionId),
      successKey: 'common.recordInactive',
      onDone: () => this.fetchList(),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // Backend đếm trang từ 1, paginator đếm từ 0 (Rule §6).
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
