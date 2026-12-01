import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ClientAppFormDialogComponent } from './components/client-app-form-dialog/client-app-form-dialog.component';
import type {
  ApDomainOption,
  ClientAppDialogMode,
  ClientAppDialogResult,
  ClientAppPageResponse,
  ClientAppSearchCriteria,
  NtfClientApp,
} from './dto/client-app.dto';
import { ClientAppService } from './services/client-app.service';
import { ClientAppStore } from './store/client-app.store';

/** Điều phối màn "Ứng dụng nhận thông báo". Component CHỈ được gọi facade (Rule §3). */
@Injectable()
export class ClientAppFacade extends FacadeRegistry {
  private readonly service = inject(ClientAppService);
  private readonly store = inject(ClientAppStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ClientAppSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly modules = this.store.getModules;

  init(): void {
    this.loadModules();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: ClientAppSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    // `currentPage` của paginator là 1-based, store giữ 0-based.
    this.store.setCurrentPage(Math.max(0, (state.currentPage ?? 1) - 1));
    this.store.setPageSize(state.recordPerPage);
    this.fetchList();
  }

  changeSort(event: { field?: string; order?: number }): void {
    if (!event.field) {
      return;
    }
    this.store.setSort(event.field, event.order === -1 ? 'DESC' : 'ASC');
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  openFormDialog(mode: ClientAppDialogMode, editData?: NtfClientApp): void {
    this.dialogService
      .openDialog(
        ClientAppFormDialogComponent,
        { mode, editData, modules: this.store.getModules() },
        { width: '720px' },
      )
      .subscribe((value) => {
        const result = value as ClientAppDialogResult | null;
        if (!result) {
          return;
        }
        this.feedback.showSuccess(
          mode === 'edit'
            ? 'notifyClientApp.message.updateSuccess'
            : 'notifyClientApp.message.createSuccess',
        );
        this.fetchList();
      });
  }

  /** Xoá **mềm** — backend đặt `STATUS=0`. */
  confirmDelete(row: NtfClientApp): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'notifyClientApp.message.deleteSuccess',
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
        next: (res: ClientAppPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }

  /** Dropdown rỗng = `AP_DOMAIN` NOTIFY_MODULE chưa seed hoặc prefix `/category/api/` chưa khai ở proxy/nginx. */
  private loadModules(): void {
    this.service.loadModules().subscribe({
      next: (v: ApDomainOption[]): void => this.store.setModules(v ?? []),
    });
  }
}
