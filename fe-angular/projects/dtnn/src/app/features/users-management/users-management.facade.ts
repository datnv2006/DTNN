import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import type { KeycloakUser, UserDialogMode, UserSearchCriteria } from './dto/users-management.dto';
import { UsersFormDialogComponent } from './components/users-form-dialog.component';
import { USERS_DEFAULT_SORT } from './constants/users-management.const';
import { UsersManagementService } from './services/users-management.service';
import { UsersManagementStore } from './store/users-management.store';

@Injectable()
export class UsersManagementFacade extends FacadeRegistry {
  private readonly service = inject(UsersManagementService);
  private readonly store = inject(UsersManagementStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: UserSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  init(): void {
    this.fetchList();
  }

  /** Facade khai ở providers của route nên sống qua lần rời màn — phải xoá cả điều kiện lọc, không chỉ store. */
  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  search(criteria: UserSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(1);
    this.store.setSort(USERS_DEFAULT_SORT.sortField, USERS_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: UserDialogMode, editData?: KeycloakUser): void {
    this.dialogService
      .openDialog(UsersFormDialogComponent, { mode, editData }, { width: '640px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const savedMode = (result as { savedMode?: UserDialogMode }).savedMode;
        this.feedback.showSuccess(
          savedMode === 'edit' ? 'usersManagement.message.updateSuccess' : 'usersManagement.message.createSuccess',
        );
        this.fetchList();
      });
  }

  confirmDelete(row: KeycloakUser): void {
    this.feedback.confirmHardDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'usersManagement.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage(),
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (response) => {
          this.store.setList(response.content ?? [], response.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
