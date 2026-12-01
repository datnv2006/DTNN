import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ApDomainService } from '../category/ap-domain/services/ap-domain.service';
import { AssignmentFormDialogComponent } from './components/assignment-form-dialog/assignment-form-dialog.component';
import {
  PERMISSION_ASSIGNMENT_DEFAULT_SORT,
  PERMISSION_STATUS_DOMAIN_TYPE,
  PERMISSION_STATUS_OPTIONS,
} from './constants/permission-config.const';
import type { PermissionAssignment, PermissionAssignmentDialogMode, PermissionAssignmentSearchCriteria } from './dto/permission-assignment.dto';
import type { PermissionStatus } from './dto/permission-rule.dto';
import { PermissionAssignmentService } from './services/permission-assignment.service';
import { PermissionAssignmentStore } from './store/permission-assignment.store';

/**
 * Facade quản lý Assignment
 */
@Injectable()
export class PermissionAssignmentFacade extends FacadeRegistry {
  private readonly service = inject(PermissionAssignmentService);
  private readonly store = inject(PermissionAssignmentStore);
  private readonly apDomainService = inject(ApDomainService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: PermissionAssignmentSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly statusOptions = this.store.getStatusOptions;

  init(): void {
    this.loadStatusOptions();
    this.fetchList();
  }

  /**
   * Trạng thái hiệu lực lấy từ AP_DOMAIN(COMMON_STATUS) — danh mục dùng chung mọi màn, thay vì
   * hardcode riêng ở đây. Gọi lỗi/chưa seed → giữ nguyên `PERMISSION_STATUS_OPTIONS` (đã là giá
   * trị mặc định của store) để dropdown không rơi vào rỗng trơn.
   */
  loadStatusOptions(): void {
    this.apDomainService.getByTypeActive(PERMISSION_STATUS_DOMAIN_TYPE).subscribe({
      next: (rows) => {
        const codes = (rows ?? [])
          .map((row) => Number(row.value ?? row.code) as PermissionStatus)
          .filter((code) => code === 0 || code === 1);
        if (codes.length) {
          this.store.setStatusOptions(this.toStatusOptions(codes));
        }
      },
    });
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: PermissionAssignmentSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(PERMISSION_ASSIGNMENT_DEFAULT_SORT.sortField, PERMISSION_ASSIGNMENT_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (state.currentPage ?? 1) - 1));
    if (state.recordPerPage) {
      this.store.setPageSize(state.recordPerPage);
    }
    this.fetchList();
  }

  openFormDialog(mode: PermissionAssignmentDialogMode, editData?: PermissionAssignment): void {
    this.dialogService
      .openDialog(AssignmentFormDialogComponent, { mode, editData }, { width: '700px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey = mode === 'EDIT' ? 'permissionConfig.assignment.message.updateSuccess' : 'permissionConfig.assignment.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        this.fetchList();
      });
  }

  confirmDelete(row: PermissionAssignment): void {
    this.feedback.confirmHardDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'permissionConfig.assignment.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  toggleStatus(row: PermissionAssignment): void {
    this.store.setLoading(true);
    this.service.toggleStatus(row.id).subscribe({
      next: () => {
        this.feedback.showSuccess('permissionConfig.assignment.message.toggleSuccess');
        this.fetchList();
      },
      error: () => this.store.setLoading(false),
    });
  }

  /** Giữ nhãn i18n cố định của FE, chỉ dùng AP_DOMAIN để biết value nào đang hiệu lực. */
  private toStatusOptions(codes: PermissionStatus[]): { label: string; value: PermissionStatus }[] {
    return codes
      .map((code) => PERMISSION_STATUS_OPTIONS.find((opt) => opt.value === code))
      .filter((opt): opt is { label: string; value: PermissionStatus } => Boolean(opt));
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
